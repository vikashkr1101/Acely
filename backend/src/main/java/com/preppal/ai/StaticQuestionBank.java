package com.preppal.ai;

import com.preppal.interview.InterviewType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ready-made questions for when every AI provider is unavailable.
 *
 * <p>They are only ever used after the user has been told the AI is busy and has chosen to carry on
 * (see {@link AiBusyException}). So they have to be worth answering: the questions a fresher is really
 * asked in each round, the standard questions of each core subject, and questions built from the
 * user's own resume lines. Never filler.
 */
@Component
public class StaticQuestionBank {

    /** One line of the user's resume, as far as this class needs to know it. */
    public record ResumeLine(String label, boolean skill) {
    }

    // ── One round type (Practice) ───────────────────────────────────────────
    private static final Map<InterviewType, List<String>> BY_TYPE = Map.of(
            InterviewType.HR, List.of(
                    "Tell me about yourself and why you're interested in this role.",
                    "Why do you want to work for this company in particular?",
                    "What are your strengths? Give one example that shows each.",
                    "What is one weakness you are working on, and what are you doing about it?",
                    "Where do you see yourself in three to five years?",
                    "Why should we hire you over other candidates with a similar background?",
                    "What kind of work environment helps you do your best work?",
                    "What salary are you expecting, and how did you arrive at that figure?",
                    "Are you open to relocating or working in shifts if the role needs it?",
                    "Do you have any questions for us?"),
            InterviewType.TECHNICAL, List.of(
                    "Pick the technology you know best. Explain how it works underneath, not just how to use it.",
                    "What happens, step by step, when a user clicks a button in a web app and data is saved to a database?",
                    "Explain the difference between a process and a thread, with an example of when you'd use each.",
                    "What is the difference between SQL and NoSQL databases, and how would you choose between them?",
                    "Explain the four pillars of object-oriented programming, with a real example of each.",
                    "How would you find out why a page or an API is slow? Walk me through what you'd check, in order.",
                    "What is an index in a database? When does it help, and when does it hurt?",
                    "How would you debug something that works on your machine but fails in production?",
                    "What is the time complexity of searching in an array, a hash map and a balanced tree? Why?",
                    "How do you make sure the code you write is correct before someone else reviews it?"),
            InterviewType.BEHAVIORAL, List.of(
                    "Tell me about a time you worked in a team. What was your part, and how did it turn out?",
                    "Describe a time you disagreed with a teammate. What did you do?",
                    "Tell me about a time something you built failed or broke. What did you do next?",
                    "Describe a time you had to learn something new very quickly.",
                    "Tell me about a time you had too much to do and not enough time. How did you decide what to do first?",
                    "Describe a time you took the lead without being asked to.",
                    "Tell me about feedback you received that was hard to hear. What did you change?",
                    "Describe a time you helped someone else succeed.",
                    "Tell me about a decision you made with incomplete information. How did you make it?",
                    "Describe the achievement you are proudest of, and what exactly you did to make it happen."),
            InterviewType.PROJECT, List.of(
                    "Walk me through one project you built: the problem it solves, and the part you personally wrote.",
                    "Why did you choose that technology stack? What else did you consider?",
                    "What was the hardest problem in that project, and how did you get past it?",
                    "How is the data stored? Describe the main tables or collections and how they relate.",
                    "How did you test it? What would break first if a thousand people used it at once?",
                    "If you had two more weeks on that project, what would you improve first, and why?",
                    "In a group project, what did you do that nobody else on the team did?",
                    "Describe one bug in that project that took you a long time to find. What was the cause?",
                    "How does a user log in, and how do you keep their data safe?",
                    "If you started that project again today, what would you do differently?"));

    // ── A full mixed interview (Mock Interview / Readiness Check) ───────────
    private static final List<GeneratedQuestion> MIXED = List.of(
            new GeneratedQuestion("Tell me about yourself and why you're interested in this role.", InterviewType.HR),
            new GeneratedQuestion("Walk me through one project you built: the problem it solves, and the part you personally wrote.", InterviewType.PROJECT),
            new GeneratedQuestion("Pick the technology you know best. Explain how it works underneath, not just how to use it.", InterviewType.TECHNICAL),
            new GeneratedQuestion("Tell me about a time you worked in a team. What was your part, and how did it turn out?", InterviewType.BEHAVIORAL),
            new GeneratedQuestion("How would you debug something that works on your machine but fails in production?", InterviewType.TECHNICAL),
            new GeneratedQuestion("Describe a time you had to learn something new very quickly.", InterviewType.BEHAVIORAL),
            new GeneratedQuestion("What was the hardest problem in one of your projects, and how did you get past it?", InterviewType.PROJECT),
            new GeneratedQuestion("What is one weakness you are working on, and what are you doing about it?", InterviewType.HR),
            new GeneratedQuestion("What happens, step by step, when a user clicks a button in a web app and data is saved to a database?", InterviewType.TECHNICAL),
            new GeneratedQuestion("Where do you see yourself in three to five years?", InterviewType.HR));

    /**
     * Ready-made questions for a Practice round or a full interview. With resume lines, the project and
     * technical questions are about those lines (numbered from 1, so they link back to the resume).
     */
    public List<GeneratedQuestion> standard(boolean mixed, InterviewType type, int count, List<ResumeLine> lines) {
        int n = Math.max(1, count);
        if (mixed) {
            List<GeneratedQuestion> out = new ArrayList<>(MIXED.subList(0, Math.min(n, MIXED.size())));
            // Swap the general project / technical questions for ones about their own resume, where we have them.
            Set<Integer> used = new LinkedHashSet<>();
            for (int i = 1; i < out.size(); i++) {   // index 0 is the opener
                InterviewType t = out.get(i).type();
                if (t != InterviewType.PROJECT && t != InterviewType.TECHNICAL) continue;
                int line = nextLine(lines, t == InterviewType.TECHNICAL, used);
                if (line < 0) continue;
                used.add(line);
                out.set(i, new GeneratedQuestion(forResumeLine(lines.get(line)).get(0), t, line + 1));
            }
            return out;
        }

        InterviewType kind = type == null ? InterviewType.TECHNICAL : type;
        List<GeneratedQuestion> out = new ArrayList<>();
        if (lines != null && !lines.isEmpty() && (kind == InterviewType.TECHNICAL || kind == InterviewType.PROJECT)) {
            // One question per line first, then a second, deeper one per line, until the round is full.
            for (int depth = 0; depth < 3 && out.size() < n; depth++) {
                Set<Integer> used = new LinkedHashSet<>();
                while (out.size() < n) {
                    int line = nextLine(lines, kind == InterviewType.TECHNICAL, used);
                    if (line < 0) break;
                    used.add(line);
                    out.add(new GeneratedQuestion(forResumeLine(lines.get(line)).get(depth), kind, line + 1));
                }
            }
        }
        for (String q : BY_TYPE.getOrDefault(kind, BY_TYPE.get(InterviewType.TECHNICAL))) {
            if (out.size() >= n) break;
            out.add(new GeneratedQuestion(q, kind));
        }
        return out;
    }

    /** The next unused line, preferring skills (for a technical question) or projects and experience. */
    private static int nextLine(List<ResumeLine> lines, boolean preferSkill, Set<Integer> used) {
        if (lines == null) return -1;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < lines.size(); i++) {
                if (used.contains(i)) continue;
                if (pass == 1 || lines.get(i).skill() == preferSkill) return i;
            }
        }
        return -1;
    }

    /** Three questions about one resume line, shallow to deep: what, how or hardest, and what else. */
    public static List<String> forResumeLine(ResumeLine line) {
        String label = line.label();
        return line.skill()
                ? List.of(
                "Your resume lists " + label + ". Where exactly have you used it, and what did you build with it?",
                "Explain how " + label + " works underneath: the part you'd need to know to debug it.",
                "When would you NOT choose " + label + ", and what would you use instead?")
                : List.of(
                "Your resume mentions “" + label + "”. Walk me through exactly what you did there and the choices you made.",
                "What was the hardest problem you hit in “" + label + "”, and how did you get past it?",
                "If you did “" + label + "” again, what would you do differently, and why?");
    }

    // ── Core subjects (Study) ───────────────────────────────────────────────
    /** One topic of a subject: a short question (2 marks) and a fuller one (5 or 10 marks, or spoken). */
    private record Concept(String topic, String brief, String full) {
    }

    private static final Map<String, List<Concept>> SUBJECTS = Map.of(
            "dbms", List.of(
                    new Concept("Normalization", "Define normalization and state why it is done.", "Explain 1NF, 2NF and 3NF with an example table, showing what problem each one removes."),
                    new Concept("Transactions & ACID", "What is a transaction in a database?", "Explain the four ACID properties and how a database ensures each one."),
                    new Concept("Indexing", "What is an index in a database?", "Explain how a B+ tree index speeds up a search, and what it costs on inserts and updates."),
                    new Concept("Joins", "State the difference between an inner join and a left outer join.", "Explain inner, left, right and full outer joins with a small example of two tables."),
                    new Concept("Concurrency control", "What is a deadlock in a database?", "Explain dirty read, non-repeatable read and phantom read, and which isolation level prevents each."),
                    new Concept("Keys & constraints", "Differentiate between a primary key and a unique key.", "Explain primary key, candidate key, foreign key and super key with an example table.")),
            "operating systems", List.of(
                    new Concept("Processes & threads", "Differentiate between a process and a thread.", "Explain the states of a process and what happens during a context switch."),
                    new Concept("CPU scheduling", "What is a CPU scheduling algorithm? Name two.", "Compare FCFS, SJF and Round Robin scheduling, with the advantage and drawback of each."),
                    new Concept("Deadlocks", "State the four necessary conditions for a deadlock.", "Explain deadlock prevention, avoidance and detection, and how the Banker's algorithm works."),
                    new Concept("Memory management", "What is fragmentation? Name its two types.", "Explain paging and segmentation and how each one deals with fragmentation."),
                    new Concept("Paging & virtual memory", "What is a page fault?", "Explain virtual memory and demand paging, and compare the FIFO and LRU page replacement algorithms."),
                    new Concept("Synchronization", "What is a critical section?", "Explain semaphores and mutexes, and how they solve the producer-consumer problem.")),
            "computer networks", List.of(
                    new Concept("OSI & TCP/IP layers", "Name the seven layers of the OSI model in order.", "Explain what each layer of the OSI model does, and how it maps to the TCP/IP model."),
                    new Concept("TCP vs UDP", "State two differences between TCP and UDP.", "Explain the TCP three-way handshake and how TCP provides reliable delivery."),
                    new Concept("HTTP & HTTPS", "What is the difference between HTTP and HTTPS?", "Explain what happens in an HTTPS connection, including the role of the TLS handshake and certificates."),
                    new Concept("DNS", "What is DNS used for?", "Explain, step by step, how a domain name is resolved to an IP address."),
                    new Concept("IP addressing & subnetting", "What is a subnet mask?", "Explain IPv4 addressing and subnetting with an example of dividing a /24 network into smaller networks."),
                    new Concept("What happens when you open a URL", "What is the role of a router in a network?", "Explain everything that happens from typing a URL in the browser to the page appearing.")),
            "oop", List.of(
                    new Concept("Encapsulation", "Define encapsulation.", "Explain encapsulation with a code example, and how access modifiers support it."),
                    new Concept("Inheritance", "What is inheritance? Name two types.", "Explain inheritance with an example, and the problem with multiple inheritance."),
                    new Concept("Polymorphism", "Differentiate between method overloading and method overriding.", "Explain compile-time and run-time polymorphism with an example of each."),
                    new Concept("Abstraction", "Define abstraction.", "Explain abstraction with a real-world example, and how it differs from encapsulation."),
                    new Concept("Interface vs abstract class", "State two differences between an interface and an abstract class.", "Explain when you would use an interface and when an abstract class, with an example of each."),
                    new Concept("SOLID principles", "What does the S in SOLID stand for?", "Explain the five SOLID principles, with a short example of one being broken and then fixed.")),
            "data structures & algorithms", List.of(
                    new Concept("Arrays & strings", "What is the time complexity of accessing an element in an array, and why?", "Explain the two-pointer technique with an example problem it solves."),
                    new Concept("Hashing", "What is a hash collision?", "Explain how a hash map works internally and how collisions are handled."),
                    new Concept("Linked lists", "State one advantage of a linked list over an array.", "Explain how to reverse a singly linked list, and how to detect a cycle in one."),
                    new Concept("Stacks & queues", "Differentiate between a stack and a queue.", "Explain how a stack is used to check balanced brackets, and where queues are used in real systems."),
                    new Concept("Trees & BST", "What property makes a binary tree a binary search tree?", "Explain inorder, preorder and postorder traversal, and the complexity of search in a BST."),
                    new Concept("Sorting", "Which sorting algorithms run in O(n log n) time?", "Compare quick sort and merge sort: how each works, and their time and space complexity."),
                    new Concept("Time & space complexity", "What does Big-O notation describe?", "Explain best, average and worst case complexity using binary search and linear search as examples.")),
            "sql", List.of(
                    new Concept("Joins", "What does an inner join return?", "Explain inner, left, right and full joins, with a query for each on two example tables."),
                    new Concept("GROUP BY & HAVING", "What is the difference between WHERE and HAVING?", "Explain GROUP BY with aggregate functions, with a query that finds departments having more than five employees."),
                    new Concept("Subqueries", "What is a correlated subquery?", "Explain subqueries with a query that finds the second highest salary, and how a join could replace it."),
                    new Concept("Indexes", "What is a clustered index?", "Explain clustered and non-clustered indexes, and how to tell whether a query is using an index."),
                    new Concept("Window functions", "What does ROW_NUMBER() do?", "Explain RANK, DENSE_RANK and ROW_NUMBER with a query that ranks employees by salary within each department."),
                    new Concept("Keys & constraints", "What does a foreign key enforce?", "Explain the constraints NOT NULL, UNIQUE, CHECK and FOREIGN KEY with an example table definition.")),
            "java", List.of(
                    new Concept("Collections", "Differentiate between an ArrayList and a LinkedList.", "Explain how HashMap works internally, including what happens on a collision."),
                    new Concept("Exception handling", "Differentiate between checked and unchecked exceptions.", "Explain try, catch, finally and try-with-resources, with an example of each."),
                    new Concept("Multithreading", "What does the synchronized keyword do?", "Explain how threads are created in Java, and how race conditions are prevented."),
                    new Concept("JVM & memory", "What is the difference between the heap and the stack?", "Explain how the JVM runs a program, and how garbage collection works."),
                    new Concept("String handling", "Why are Strings immutable in Java?", "Compare String, StringBuilder and StringBuffer, and explain the string pool."),
                    new Concept("Java 8 features", "What is a lambda expression?", "Explain streams and functional interfaces in Java 8, with an example that filters and maps a list.")),
            "system design basics", List.of(
                    new Concept("Scalability", "Differentiate between vertical and horizontal scaling.", "Explain how you would scale a web application from one hundred users to one million."),
                    new Concept("Caching", "What is a cache, and why is it used?", "Explain where caching can be added in a web application, and how cached data is kept from going stale."),
                    new Concept("Load balancing", "What does a load balancer do?", "Explain load balancing algorithms such as round robin and least connections, and what happens when a server fails."),
                    new Concept("SQL vs NoSQL", "Give one case where NoSQL is a better fit than SQL.", "Compare SQL and NoSQL databases on structure, scaling and consistency, with an example use of each."),
                    new Concept("REST API design", "What makes an API RESTful?", "Design the REST endpoints for a simple library system, including methods, paths and status codes."),
                    new Concept("Message queues", "What is a message queue?", "Explain why a message queue is used between two services, with an example such as sending emails.")));

    private static final List<String> ANY_SUBJECT = List.of(
            "Explain the core idea of %s in your own words, with an example.",
            "Which two concepts in %s are most often confused? Explain how they differ.",
            "Describe a real situation where %s matters, and why.",
            "What is one common mistake people make with %s, and how would you avoid it?",
            "Pick one important term from %s, define it, and say why it matters.",
            "What are the main trade-offs or limitations to know about in %s?",
            "How would you explain %s to someone who has never studied it?",
            "What part of %s is asked most often in interviews, and how would you answer it?");

    /**
     * One question per slot for a subject round. {@code marks} gives each slot's marks (null = spoken
     * interview style). A built-in subject gets its standard questions, on the chosen topic if there is
     * one; any other subject or topic gets general questions that still name it.
     */
    public List<String> forSubject(String subject, String topic, List<Integer> marks) {
        List<Concept> all = SUBJECTS.get(subject == null ? "" : subject.trim().toLowerCase());
        String wanted = topic == null ? "" : topic.trim();
        List<Concept> pool = new ArrayList<>();
        if (all != null) {
            if (wanted.isEmpty()) pool.addAll(all);
            else all.stream().filter(c -> c.topic().equalsIgnoreCase(wanted)).forEach(pool::add);
        }
        String focus = wanted.isEmpty() ? subject : wanted;
        Set<String> used = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < marks.size(); i++) {
            Integer m = marks.get(i);
            String pick = null;
            if (!pool.isEmpty()) {
                Concept c = pool.get(i % pool.size());
                boolean brief = m != null && m <= 2;
                String first = brief ? c.brief() : c.full();
                String second = brief ? c.full() : c.brief();
                pick = !used.contains(first) ? first : !used.contains(second) ? second : null;
            }
            for (int k = 0; pick == null && k < ANY_SUBJECT.size(); k++) {
                String general = ANY_SUBJECT.get((i + k) % ANY_SUBJECT.size()).formatted(focus);
                if (!used.contains(general)) pick = general;
            }
            if (pick == null) pick = ANY_SUBJECT.get(i % ANY_SUBJECT.size()).formatted(focus);
            used.add(pick);
            out.add(pick);
        }
        return out;
    }
}
