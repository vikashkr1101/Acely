package com.preppal.study;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Storage + search for notes chunks. Plain SQL on purpose: the pgvector column and the tsvector
 * search aren't things JPA models, and seeing the actual queries is the point.
 *
 * Every search is scoped to ONE document, so results can never cross users or documents.
 */
@Repository
public class ChunkStore {

    @PersistenceContext
    private EntityManager em;

    /** A stored chunk (without its vector — nothing outside the search needs it). */
    public record StoredChunk(UUID id, UUID documentId, int ordinal, String heading, String content) {
    }

    /** Store one chunk; {@code embedding} may be null (embeddings unavailable → keyword search only). */
    public void insert(UUID documentId, TextChunker.Chunk chunk, float[] embedding) {
        // Two statements rather than binding a null vector: an untyped null can't be cast to vector.
        Query q = embedding == null
                ? em.createNativeQuery("""
                        insert into document_chunks (id, document_id, ordinal, heading, content)
                        values (:id, :doc, :ordinal, :heading, :content)""")
                : em.createNativeQuery("""
                        insert into document_chunks (id, document_id, ordinal, heading, content, embedding)
                        values (:id, :doc, :ordinal, :heading, :content, cast(:embedding as vector))""")
                        .setParameter("embedding", literal(embedding));
        q.setParameter("id", UUID.randomUUID())
                .setParameter("doc", documentId)
                .setParameter("ordinal", chunk.ordinal())
                .setParameter("heading", chunk.heading() == null ? "" : chunk.heading())
                .setParameter("content", chunk.content())
                .executeUpdate();
    }

    /** Chunks of a document that still have no vector (embedding failed at upload). */
    public List<StoredChunk> withoutEmbedding(UUID documentId) {
        return map(em.createNativeQuery("""
                        select id, document_id, ordinal, heading, content from document_chunks
                        where document_id = :doc and embedding is null order by ordinal""")
                .setParameter("doc", documentId));
    }

    public void setEmbedding(UUID chunkId, float[] embedding) {
        em.createNativeQuery("update document_chunks set embedding = cast(:embedding as vector) where id = :id")
                .setParameter("embedding", literal(embedding))
                .setParameter("id", chunkId)
                .executeUpdate();
    }

    public List<StoredChunk> byDocument(UUID documentId) {
        return map(em.createNativeQuery("""
                        select id, document_id, ordinal, heading, content from document_chunks
                        where document_id = :doc order by ordinal""")
                .setParameter("doc", documentId));
    }

    public List<StoredChunk> byDocuments(Collection<UUID> documentIds) {
        if (documentIds.isEmpty()) return List.of();
        return map(em.createNativeQuery("""
                        select id, document_id, ordinal, heading, content from document_chunks
                        where document_id in (:docs) order by document_id, ordinal""")
                .setParameter("docs", documentIds));
    }

    public List<StoredChunk> byIds(Collection<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        return map(em.createNativeQuery("""
                        select id, document_id, ordinal, heading, content from document_chunks
                        where id in (:ids)""")
                .setParameter("ids", ids));
    }

    /** A semantic match and how far it is from the query (cosine distance: 0 = same meaning, 1 = unrelated). */
    public record Hit(UUID id, double distance) {
    }

    /** Semantic search: the chunks whose meaning is closest to the query vector, nearest first. */
    @SuppressWarnings("unchecked")
    public List<Hit> nearest(UUID documentId, float[] queryVector, int limit) {
        List<Object[]> rows = em.createNativeQuery("""
                        select id, embedding <=> cast(:q as vector) as distance from document_chunks
                        where document_id = :doc and embedding is not null
                        order by distance
                        limit :limit""")
                .setParameter("doc", documentId)
                .setParameter("q", literal(queryVector))
                .setParameter("limit", limit)
                .getResultList();
        List<Hit> out = new ArrayList<>();
        for (Object[] r : rows) out.add(new Hit((UUID) r[0], ((Number) r[1]).doubleValue()));
        return out;
    }

    /** document id → how many chunks it has (for the list view, without loading any text). */
    @SuppressWarnings("unchecked")
    public java.util.Map<UUID, List<UUID>> idsByDocument(Collection<UUID> documentIds) {
        java.util.Map<UUID, List<UUID>> out = new java.util.HashMap<>();
        if (documentIds.isEmpty()) return out;
        List<Object[]> rows = em.createNativeQuery(
                        "select document_id, id from document_chunks where document_id in (:docs)")
                .setParameter("docs", documentIds)
                .getResultList();
        for (Object[] r : rows) out.computeIfAbsent((UUID) r[0], k -> new ArrayList<>()).add((UUID) r[1]);
        return out;
    }

    /** Keyword search: chunks containing any of the query's words, best match first. */
    public List<UUID> keyword(UUID documentId, String query, int limit) {
        String tsQuery = orQuery(query);
        if (tsQuery.isEmpty()) return List.of();
        return ids(em.createNativeQuery("""
                        select id from document_chunks
                        where document_id = :doc and tsv @@ to_tsquery('english', :q)
                        order by ts_rank(tsv, to_tsquery('english', :q)) desc, ordinal
                        limit :limit""")
                .setParameter("doc", documentId)
                .setParameter("q", tsQuery)
                .setParameter("limit", limit));
    }

    /**
     * "normal forms in dbms" → "normal | forms | in | dbms". OR, not AND: a topic typed by a student
     * rarely appears word-for-word, and ranking already favours chunks that match more of it.
     * Only letters/digits survive, so nothing the user types can reach tsquery syntax.
     */
    static String orQuery(String query) {
        Set<String> words = new LinkedHashSet<>();
        for (String w : query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{Nd}]+")) {
            if (w.length() >= 2 && words.size() < 12) words.add(w);
        }
        return String.join(" | ", words);
    }

    /** pgvector's text form: [0.1,0.2,…]. */
    static String literal(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }

    @SuppressWarnings("unchecked")
    private static List<StoredChunk> map(Query q) {
        List<StoredChunk> out = new ArrayList<>();
        for (Object[] r : (List<Object[]>) q.getResultList()) {
            String heading = (String) r[3];
            out.add(new StoredChunk((UUID) r[0], (UUID) r[1], ((Number) r[2]).intValue(),
                    heading == null || heading.isBlank() ? null : heading, (String) r[4]));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<UUID> ids(Query q) {
        List<UUID> out = new ArrayList<>();
        for (Object r : (List<Object>) q.getResultList()) out.add((UUID) r);
        return out;
    }
}
