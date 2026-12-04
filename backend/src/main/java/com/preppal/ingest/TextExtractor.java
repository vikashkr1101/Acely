package com.preppal.ingest;

import com.preppal.common.InvalidInputException;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads the TEXT out of an uploaded resume / notes file (PDF, DOCX, TXT/MD). The file is parsed from
 * a temp file that is deleted before this returns — we never keep the upload, only its text.
 *
 * Built for a small (512 MB) free-tier instance: one parse at a time, PDFBox spools its working data
 * to disk instead of the heap, pages are capped, and a document that still exhausts memory is turned
 * into a friendly error rather than taking the request thread down.
 */
@Component
@Slf4j
public class TextExtractor {

    /** Pages we read from a PDF. Longer documents are cut here (the caller's length limit then applies). */
    static final int MAX_PDF_PAGES = 60;
    /** Cap on the uncompressed size of the one XML part we read from a DOCX (zip-bomb guard). */
    private static final int MAX_DOCX_XML_BYTES = 12 * 1024 * 1024;

    private static final String UNREADABLE =
            "We couldn't read that file. Try a different export of it, or paste the text instead.";

    /** Parsing is the memory-heavy step — never run two at once on a small instance. */
    private final Semaphore oneAtATime = new Semaphore(1);

    public String extract(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new InvalidInputException("That file is empty.");
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        Kind kind = kindOf(name);

        boolean acquired = false;
        File tmp = null;
        try {
            acquired = oneAtATime.tryAcquire(20, TimeUnit.SECONDS);
            if (!acquired) throw new InvalidInputException("We're busy reading another file: please try again in a moment.");
            tmp = File.createTempFile("acely-upload-", ".bin");
            file.transferTo(tmp.toPath());
            return switch (kind) {
                case PDF -> pdf(tmp);
                case DOCX -> docx(tmp);
                case TEXT -> new String(Files.readAllBytes(tmp.toPath()), StandardCharsets.UTF_8);
            };
        } catch (InvalidInputException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InvalidInputException(UNREADABLE);
        } catch (OutOfMemoryError e) {
            log.warn("Upload too heavy to parse ({} bytes, {})", file.getSize(), kind);
            throw new InvalidInputException("That file is too heavy for us to read. Try a smaller export, or paste the text instead.");
        } catch (Exception e) {
            log.warn("Could not read upload ({}): {}", kind, e.toString());
            throw new InvalidInputException(UNREADABLE);
        } finally {
            if (tmp != null && !tmp.delete()) tmp.deleteOnExit();
            if (acquired) oneAtATime.release();
        }
    }

    private enum Kind { PDF, DOCX, TEXT }

    private static Kind kindOf(String name) {
        if (name.endsWith(".pdf")) return Kind.PDF;
        if (name.endsWith(".docx")) return Kind.DOCX;
        if (name.endsWith(".txt") || name.endsWith(".md")) return Kind.TEXT;
        if (name.endsWith(".doc")) {
            throw new InvalidInputException("Old .doc files aren't supported: save it as PDF or .docx and upload that.");
        }
        throw new InvalidInputException("Upload a PDF, DOCX or TXT file: or paste the text instead.");
    }

    private static String pdf(File f) throws Exception {
        // createTempFileOnlyStreamCache → PDFBox keeps decoded streams on disk, not in the Java heap.
        try (PDDocument doc = Loader.loadPDF(f, IOUtils.createTempFileOnlyStreamCache())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(Math.min(doc.getNumberOfPages(), MAX_PDF_PAGES));
            String text = stripper.getText(doc);
            // Pages exist but almost no text → it's a scan (images of text). We don't OCR.
            if (doc.getNumberOfPages() > 0 && text.replaceAll("\\s+", "").length() < 80) {
                throw new InvalidInputException(
                        "This PDF looks like a scan (images, not text), so we can't read it. "
                        + "Upload a text-based PDF, or paste the text instead.");
            }
            return text;
        } catch (InvalidPasswordException e) {
            throw new InvalidInputException("That PDF is password-protected: remove the password and upload it again.");
        }
    }

    /** A .docx is a zip; the body is word/document.xml. Read its paragraphs without a heavy Office library. */
    private static String docx(File f) throws Exception {
        byte[] xml = null;
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(f.toPath()))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if ("word/document.xml".equals(e.getName())) {
                    xml = readCapped(zip, MAX_DOCX_XML_BYTES);
                    break;
                }
            }
        }
        if (xml == null) throw new InvalidInputException(UNREADABLE);

        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);                 // no DTDs / external entities
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        StringBuilder out = new StringBuilder();
        XMLStreamReader r = factory.createXMLStreamReader(new ByteArrayInputStream(xml));
        try {
            boolean inText = false;
            while (r.hasNext()) {
                int ev = r.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    switch (r.getLocalName()) {
                        case "t" -> inText = true;
                        case "tab" -> out.append('\t');
                        case "br", "cr" -> out.append('\n');
                        default -> { }
                    }
                } else if (ev == XMLStreamConstants.END_ELEMENT) {
                    switch (r.getLocalName()) {
                        case "t" -> inText = false;
                        case "p" -> out.append('\n');      // paragraph
                        case "tc" -> out.append('\t');     // table cell
                        default -> { }
                    }
                } else if (inText && (ev == XMLStreamConstants.CHARACTERS || ev == XMLStreamConstants.CDATA)) {
                    out.append(r.getText());
                }
            }
        } finally {
            r.close();
        }
        return out.toString();
    }

    private static byte[] readCapped(InputStream in, int max) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int total = 0;
        for (int n; (n = in.read(chunk)) != -1; ) {
            total += n;
            if (total > max) throw new InvalidInputException("That document is too large for us to read.");
            buf.write(chunk, 0, n);
        }
        return buf.toByteArray();
    }
}
