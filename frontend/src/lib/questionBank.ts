// The public "interview questions" pages (/interview-questions/…). Real questions a fresher is asked,
// by subject and by round, each with a line on what a good answer covers. These pages exist so that
// someone searching for "DBMS interview questions for freshers" can find Acely and try the questions.
//
// The subject questions are the same ones the backend uses as ready-made questions
// (StaticQuestionBank.java). If you change one list, change the other.

export interface BankTopic {
  topic: string;
  /** A short, definition-style question (2 marks in an exam). */
  brief: string;
  /** A fuller question (5 or 10 marks, or asked out loud in an interview). */
  full: string;
  /** What a good answer covers. */
  covers: string;
}

export interface BankPage {
  slug: string;
  /** Name used in headings, e.g. "DBMS". */
  name: string;
  /** Longer name for the first mention, e.g. "Database Management Systems (DBMS)". */
  longName: string;
  kind: "subject" | "round";
  /** For a subject: the value Study expects (?subject=…). For a round: the Practice type. */
  appTarget: string;
  intro: string;
  topics: BankTopic[];
  /** Three or four pieces of advice specific to this subject or round. */
  advice: string[];
}

export const BANK: BankPage[] = [
  {
    slug: "dbms", name: "DBMS", longName: "Database Management Systems (DBMS)", kind: "subject", appTarget: "DBMS",
    intro: "DBMS is asked in almost every fresher technical round, because every application stores data. Interviewers start with definitions and quickly move to why: why normalize, why index, why transactions.",
    topics: [
      { topic: "Normalization", brief: "Define normalization and state why it is done.", full: "Explain 1NF, 2NF and 3NF with an example table, showing what problem each one removes.", covers: "Redundancy and update, insert and delete anomalies; atomic values for 1NF, no partial dependency for 2NF, no transitive dependency for 3NF; one table split step by step." },
      { topic: "Transactions & ACID", brief: "What is a transaction in a database?", full: "Explain the four ACID properties and how a database ensures each one.", covers: "Atomicity (undo log, rollback), consistency (constraints), isolation (locks or MVCC, isolation levels), durability (write-ahead log); a bank transfer as the example." },
      { topic: "Indexing", brief: "What is an index in a database?", full: "Explain how a B+ tree index speeds up a search, and what it costs on inserts and updates.", covers: "Sorted keys in a balanced tree, a few page reads instead of a full scan, linked leaves for range queries; slower writes and extra storage as the cost." },
      { topic: "Joins", brief: "State the difference between an inner join and a left outer join.", full: "Explain inner, left, right and full outer joins with a small example of two tables.", covers: "Which rows survive in each join, NULLs for the unmatched side, and a two-table example such as students and departments." },
      { topic: "Concurrency control", brief: "What is a deadlock in a database?", full: "Explain dirty read, non-repeatable read and phantom read, and which isolation level prevents each.", covers: "The three read problems with a two-transaction example each; read committed, repeatable read and serializable; the trade-off with speed." },
      { topic: "Keys & constraints", brief: "Differentiate between a primary key and a unique key.", full: "Explain primary key, candidate key, foreign key and super key with an example table.", covers: "Uniqueness and NULL rules, one primary key per table, how a foreign key enforces referential integrity, and each key pointed out on one example table." },
    ],
    advice: [
      "Always give a small table as an example. A definition alone sounds memorised.",
      "Be ready to write a query: second highest salary, a join with GROUP BY, and finding duplicates come up again and again.",
      "When asked about indexes or normalization, mention the cost as well as the benefit. That is what separates a good answer.",
    ],
  },
  {
    slug: "operating-systems", name: "Operating Systems", longName: "Operating Systems (OS)", kind: "subject", appTarget: "Operating Systems",
    intro: "Operating Systems questions check whether you understand what happens underneath your program: how it gets CPU time and memory, and what goes wrong when many things run at once.",
    topics: [
      { topic: "Processes & threads", brief: "Differentiate between a process and a thread.", full: "Explain the states of a process and what happens during a context switch.", covers: "Separate address space versus shared memory; new, ready, running, waiting and terminated; what is saved and restored in a context switch, and why it costs time." },
      { topic: "CPU scheduling", brief: "What is a CPU scheduling algorithm? Name two.", full: "Compare FCFS, SJF and Round Robin scheduling, with the advantage and drawback of each.", covers: "Convoy effect in FCFS, starvation in SJF, the time quantum in Round Robin; waiting time and turnaround time on a small example." },
      { topic: "Deadlocks", brief: "State the four necessary conditions for a deadlock.", full: "Explain deadlock prevention, avoidance and detection, and how the Banker's algorithm works.", covers: "Mutual exclusion, hold and wait, no preemption, circular wait; breaking one condition to prevent it; safe state and the Banker's algorithm; detection with a wait-for graph." },
      { topic: "Memory management", brief: "What is fragmentation? Name its two types.", full: "Explain paging and segmentation and how each one deals with fragmentation.", covers: "Internal versus external fragmentation; fixed-size pages and the page table; variable-size segments; which kind of fragmentation each one leaves." },
      { topic: "Paging & virtual memory", brief: "What is a page fault?", full: "Explain virtual memory and demand paging, and compare the FIFO and LRU page replacement algorithms.", covers: "Using disk to extend memory, loading pages only when needed, the steps of a page fault; FIFO versus LRU on a reference string; thrashing." },
      { topic: "Synchronization", brief: "What is a critical section?", full: "Explain semaphores and mutexes, and how they solve the producer-consumer problem.", covers: "Race conditions, mutual exclusion; a mutex as a lock with an owner, a semaphore as a counter; the producer-consumer solution with empty, full and mutex." },
    ],
    advice: [
      "Process versus thread and the four deadlock conditions are asked so often that you should be able to say them without thinking.",
      "For scheduling and page replacement, practise one small numeric example by hand. Interviewers like to give one.",
      "Connect it to something real: a browser's tabs as processes, or two threads updating one counter.",
    ],
  },
  {
    slug: "computer-networks", name: "Computer Networks", longName: "Computer Networks (CN)", kind: "subject", appTarget: "Computer Networks",
    intro: "Computer Networks questions test whether you know how data actually travels. One question covers most of the subject, and it is asked constantly: what happens when you type a URL and press Enter?",
    topics: [
      { topic: "OSI & TCP/IP layers", brief: "Name the seven layers of the OSI model in order.", full: "Explain what each layer of the OSI model does, and how it maps to the TCP/IP model.", covers: "One line and one example protocol per layer; which OSI layers the four TCP/IP layers combine." },
      { topic: "TCP vs UDP", brief: "State two differences between TCP and UDP.", full: "Explain the TCP three-way handshake and how TCP provides reliable delivery.", covers: "Connection-oriented versus connectionless; SYN, SYN-ACK, ACK; sequence numbers, acknowledgements and retransmission; where UDP is the better choice." },
      { topic: "HTTP & HTTPS", brief: "What is the difference between HTTP and HTTPS?", full: "Explain what happens in an HTTPS connection, including the role of the TLS handshake and certificates.", covers: "Encryption and identity; the certificate proving who the server is; agreeing on a session key; common status codes and methods." },
      { topic: "DNS", brief: "What is DNS used for?", full: "Explain, step by step, how a domain name is resolved to an IP address.", covers: "Browser and OS cache, the resolver, root, TLD and authoritative servers; A records; why caching and TTL matter." },
      { topic: "IP addressing & subnetting", brief: "What is a subnet mask?", full: "Explain IPv4 addressing and subnetting with an example of dividing a /24 network into smaller networks.", covers: "Network and host parts, CIDR notation, how many hosts a prefix allows; a /24 split into four /26 networks; private versus public addresses." },
      { topic: "What happens when you open a URL", brief: "What is the role of a router in a network?", full: "Explain everything that happens from typing a URL in the browser to the page appearing.", covers: "DNS lookup, TCP handshake, TLS handshake, the HTTP request and response, then the browser parsing HTML and loading CSS, scripts and images." },
    ],
    advice: [
      "Prepare the URL question as a two-minute answer in order: DNS, TCP, TLS, HTTP, render. It shows you know the whole subject.",
      "Learn one protocol and one device for each OSI layer. Layer questions are usually about those.",
      "Know why a video call uses UDP and a bank website uses TCP. Reasons matter more than lists.",
    ],
  },
  {
    slug: "oop", name: "OOP", longName: "Object-Oriented Programming (OOP)", kind: "subject", appTarget: "OOP",
    intro: "OOP questions are asked whatever language you use. Interviewers want each concept explained with a real example and, ideally, a few lines of code in the language on your resume.",
    topics: [
      { topic: "Encapsulation", brief: "Define encapsulation.", full: "Explain encapsulation with a code example, and how access modifiers support it.", covers: "Data and the methods that use it kept together, fields hidden behind methods, private and public; a bank account whose balance can only change through deposit and withdraw." },
      { topic: "Inheritance", brief: "What is inheritance? Name two types.", full: "Explain inheritance with an example, and the problem with multiple inheritance.", covers: "Reusing and extending a parent class, the is-a relationship; single, multilevel and hierarchical; the diamond problem and how interfaces avoid it." },
      { topic: "Polymorphism", brief: "Differentiate between method overloading and method overriding.", full: "Explain compile-time and run-time polymorphism with an example of each.", covers: "Same name, different parameters decided at compile time; a child redefining a parent method decided at run time; one example of each." },
      { topic: "Abstraction", brief: "Define abstraction.", full: "Explain abstraction with a real-world example, and how it differs from encapsulation.", covers: "Showing what something does and hiding how; abstract classes and interfaces; abstraction is about design, encapsulation is about protecting data." },
      { topic: "Interface vs abstract class", brief: "State two differences between an interface and an abstract class.", full: "Explain when you would use an interface and when an abstract class, with an example of each.", covers: "Many interfaces but one parent class; shared state and code in an abstract class; a capability (interface) versus a base type (abstract class)." },
      { topic: "SOLID principles", brief: "What does the S in SOLID stand for?", full: "Explain the five SOLID principles, with a short example of one being broken and then fixed.", covers: "One line for each of the five; a class doing two jobs split into two as the single-responsibility example." },
    ],
    advice: [
      "Have one example per pillar from your own project, not the textbook animal and dog.",
      "Overloading versus overriding and interface versus abstract class are the two most asked comparisons. Answer them point by point.",
      "If you list Java, C++ or Python on your resume, be ready to write the example in that language.",
    ],
  },
  {
    slug: "data-structures-algorithms", name: "DSA", longName: "Data Structures and Algorithms (DSA)", kind: "subject", appTarget: "Data Structures & Algorithms",
    intro: "Besides the coding round, DSA is asked as concept questions: how a structure works inside, when to use it, and what each operation costs.",
    topics: [
      { topic: "Arrays & strings", brief: "What is the time complexity of accessing an element in an array, and why?", full: "Explain the two-pointer technique with an example problem it solves.", covers: "Contiguous memory and index arithmetic giving O(1) access; two indexes moving toward each other or at different speeds; a pair-sum in a sorted array as the example." },
      { topic: "Hashing", brief: "What is a hash collision?", full: "Explain how a hash map works internally and how collisions are handled.", covers: "Hash function to a bucket index, chaining and open addressing, load factor and resizing; average O(1) and worst case O(n)." },
      { topic: "Linked lists", brief: "State one advantage of a linked list over an array.", full: "Explain how to reverse a singly linked list, and how to detect a cycle in one.", covers: "Three pointers to reverse in place; slow and fast pointers to detect a cycle; O(n) time and O(1) space for both." },
      { topic: "Stacks & queues", brief: "Differentiate between a stack and a queue.", full: "Explain how a stack is used to check balanced brackets, and where queues are used in real systems.", covers: "LIFO versus FIFO; push on open and pop on close for brackets; function calls and undo for stacks, task scheduling and message buffers for queues." },
      { topic: "Trees & BST", brief: "What property makes a binary tree a binary search tree?", full: "Explain inorder, preorder and postorder traversal, and the complexity of search in a BST.", covers: "Left smaller, right larger; inorder gives sorted order; O(log n) when balanced and O(n) when skewed." },
      { topic: "Sorting", brief: "Which sorting algorithms run in O(n log n) time?", full: "Compare quick sort and merge sort: how each works, and their time and space complexity.", covers: "Partition around a pivot versus divide and merge; quick sort's O(n²) worst case and in-place sorting; merge sort's extra O(n) space and stability." },
      { topic: "Time & space complexity", brief: "What does Big-O notation describe?", full: "Explain best, average and worst case complexity using binary search and linear search as examples.", covers: "Growth with input size, ignoring constants; O(1), O(log n) and O(n) cases for the two searches; why binary search needs sorted data." },
    ],
    advice: [
      "For every structure, know the cost of insert, delete and search, and why.",
      "Say the brute-force approach first, then improve it. A working answer beats a stuck clever one.",
      "State the time and space complexity at the end of every answer without being asked.",
    ],
  },
  {
    slug: "sql", name: "SQL", longName: "SQL", kind: "subject", appTarget: "SQL",
    intro: "SQL questions are practical. You will be given two small tables and asked to write a query, then asked why you wrote it that way.",
    topics: [
      { topic: "Joins", brief: "What does an inner join return?", full: "Explain inner, left, right and full joins, with a query for each on two example tables.", covers: "Matching rows only versus keeping one or both sides; NULLs for missing matches; the ON condition; one query per join on the same two tables." },
      { topic: "GROUP BY & HAVING", brief: "What is the difference between WHERE and HAVING?", full: "Explain GROUP BY with aggregate functions, with a query that finds departments having more than five employees.", covers: "WHERE filters rows before grouping, HAVING filters groups after; COUNT, SUM and AVG; GROUP BY department HAVING COUNT(*) > 5." },
      { topic: "Subqueries", brief: "What is a correlated subquery?", full: "Explain subqueries with a query that finds the second highest salary, and how a join could replace it.", covers: "A query inside a query; correlated ones run once per outer row; MAX below MAX, or LIMIT with OFFSET; when a join is faster." },
      { topic: "Indexes", brief: "What is a clustered index?", full: "Explain clustered and non-clustered indexes, and how to tell whether a query is using an index.", covers: "Clustered decides the physical row order, so one per table; non-clustered is a separate structure pointing at rows; reading the plan with EXPLAIN." },
      { topic: "Window functions", brief: "What does ROW_NUMBER() do?", full: "Explain RANK, DENSE_RANK and ROW_NUMBER with a query that ranks employees by salary within each department.", covers: "OVER with PARTITION BY and ORDER BY; how the three treat ties; top N per group as the classic use." },
      { topic: "Keys & constraints", brief: "What does a foreign key enforce?", full: "Explain the constraints NOT NULL, UNIQUE, CHECK and FOREIGN KEY with an example table definition.", covers: "What each one rejects; referential integrity and ON DELETE behaviour; one CREATE TABLE showing all four." },
    ],
    advice: [
      "Practise writing queries by hand. Second highest salary, duplicates, and top N per group are the classics.",
      "Know the order SQL runs in: FROM, WHERE, GROUP BY, HAVING, SELECT, ORDER BY. It explains most mistakes.",
      "Say your query out loud as you write it, then check it against a two-row example.",
    ],
  },
  {
    slug: "java", name: "Java", longName: "Java", kind: "subject", appTarget: "Java",
    intro: "If Java is on your resume, expect questions that go under the surface: how collections work inside, what the JVM does, and what happens when two threads touch the same data.",
    topics: [
      { topic: "Collections", brief: "Differentiate between an ArrayList and a LinkedList.", full: "Explain how HashMap works internally, including what happens on a collision.", covers: "hashCode to a bucket, equals to find the key, a linked list turning into a tree in a crowded bucket, load factor 0.75 and resizing." },
      { topic: "Exception handling", brief: "Differentiate between checked and unchecked exceptions.", full: "Explain try, catch, finally and try-with-resources, with an example of each.", covers: "Checked must be handled or declared; finally always runs; try-with-resources closes automatically; throw versus throws." },
      { topic: "Multithreading", brief: "What does the synchronized keyword do?", full: "Explain how threads are created in Java, and how race conditions are prevented.", covers: "Thread, Runnable and executors; a shared counter as the race; synchronized, locks, volatile and atomic classes." },
      { topic: "JVM & memory", brief: "What is the difference between the heap and the stack?", full: "Explain how the JVM runs a program, and how garbage collection works.", covers: "Source to bytecode to the JVM, class loading and JIT; objects on the heap, calls and locals on the stack; unreachable objects collected, young and old generations." },
      { topic: "String handling", brief: "Why are Strings immutable in Java?", full: "Compare String, StringBuilder and StringBuffer, and explain the string pool.", covers: "Safety, caching and use as map keys; StringBuilder for building text, StringBuffer when threads share it; literals reused from the pool, == versus equals." },
      { topic: "Java 8 features", brief: "What is a lambda expression?", full: "Explain streams and functional interfaces in Java 8, with an example that filters and maps a list.", covers: "An interface with one abstract method; filter, map and collect in one pipeline; Optional and default methods." },
    ],
    advice: [
      "HashMap internals and == versus equals are the most asked Java questions for freshers. Know both cold.",
      "Be ready to write a small class with a constructor, a getter and an overridden method.",
      "Link answers to your project: where you used a collection, an exception, or a stream.",
    ],
  },
  {
    slug: "system-design", name: "System Design", longName: "System Design basics", kind: "subject", appTarget: "System Design basics",
    intro: "Freshers are not asked to design a whole product. You are asked the basics: what happens when more users arrive, and which building block solves which problem.",
    topics: [
      { topic: "Scalability", brief: "Differentiate between vertical and horizontal scaling.", full: "Explain how you would scale a web application from one hundred users to one million.", covers: "A bigger machine versus more machines; then a load balancer, stateless servers, caching, database replicas and a queue, each added when a limit is reached." },
      { topic: "Caching", brief: "What is a cache, and why is it used?", full: "Explain where caching can be added in a web application, and how cached data is kept from going stale.", covers: "Browser, CDN, application and database caches; expiry times and clearing on update; what happens on a cache miss." },
      { topic: "Load balancing", brief: "What does a load balancer do?", full: "Explain load balancing algorithms such as round robin and least connections, and what happens when a server fails.", covers: "Spreading requests across servers; health checks removing a dead server; why sessions should not live on one server." },
      { topic: "SQL vs NoSQL", brief: "Give one case where NoSQL is a better fit than SQL.", full: "Compare SQL and NoSQL databases on structure, scaling and consistency, with an example use of each.", covers: "Fixed schema and joins versus flexible documents; scaling up versus out; strong versus eventual consistency; orders in SQL, activity feeds in NoSQL." },
      { topic: "REST API design", brief: "What makes an API RESTful?", full: "Design the REST endpoints for a simple library system, including methods, paths and status codes.", covers: "Resources as nouns, GET, POST, PUT and DELETE, statelessness; /books and /books/{id}; 200, 201, 400, 404." },
      { topic: "Message queues", brief: "What is a message queue?", full: "Explain why a message queue is used between two services, with an example such as sending emails.", covers: "The sender does not wait for the receiver; work survives a crash and is retried; sign-up responding at once while the welcome email is sent later." },
    ],
    advice: [
      "Start every design answer by asking how many users and what the main action is.",
      "Draw or describe boxes in order: client, load balancer, servers, cache, database.",
      "Name the trade-off each time you add something. A cache is fast but can be stale.",
    ],
  },
  {
    slug: "hr", name: "HR", longName: "HR round", kind: "round", appTarget: "HR",
    intro: "The HR round decides whether you want this job and whether you will fit. The questions are predictable, which means a prepared, honest answer stands out.",
    topics: [
      { topic: "Introduction", brief: "Tell me about yourself.", full: "Walk me through your background and why you are interested in this role.", covers: "Present, past, future in about a minute: what you do now, one or two things that led here, and why this role is the next step." },
      { topic: "Motivation", brief: "Why do you want to work for this company?", full: "Why should we hire you over other candidates with a similar background?", covers: "Something specific about the company, then two or three of its needs matched to your strengths with proof." },
      { topic: "Strengths and weaknesses", brief: "What are your strengths?", full: "What is one weakness you are working on, and what are you doing about it?", covers: "One strength with an example; a real, fixable weakness and the step you have already taken. Never a disguised strength." },
      { topic: "Goals", brief: "Where do you see yourself in five years?", full: "What kind of work environment helps you do your best work?", covers: "Growth that fits this role, not a different career; an honest picture that matches how the company works." },
      { topic: "Salary and logistics", brief: "What salary are you expecting?", full: "Are you open to relocating or working in shifts if the role needs it?", covers: "Market standard for the role and openness to discuss; a clear yes, or an honest limit stated positively." },
      { topic: "Closing", brief: "Do you have any questions for us?", full: "Is there anything else you would like us to know about you?", covers: "Two real questions about the first months or the team; one thing your resume does not show." },
    ],
    advice: [
      "Write your 'tell me about yourself' and say it out loud until it takes about a minute.",
      "Read the company's website and one recent piece of news before the interview.",
      "Always have two questions ready for the end. Saying 'no questions' looks uninterested.",
    ],
  },
  {
    slug: "behavioral", name: "Behavioral", longName: "Behavioral round", kind: "round", appTarget: "BEHAVIORAL",
    intro: "Behavioral questions start with 'tell me about a time when'. They are answered with a real story, told in order: the situation, your task, what you did, and the result.",
    topics: [
      { topic: "Teamwork", brief: "Tell me about a time you worked in a team.", full: "Describe a time you helped someone else on your team succeed.", covers: "Your own part, not the team's; what you did and what changed because of it." },
      { topic: "Conflict", brief: "Describe a time you disagreed with a teammate.", full: "Tell me about feedback you received that was hard to hear. What did you change?", covers: "The disagreement stated fairly, what you did to resolve it, and what you would repeat. No blaming." },
      { topic: "Failure", brief: "Tell me about a time something you built failed.", full: "Describe a mistake you made and what you did afterwards.", covers: "A real, small failure, your part in it, the fix, and the habit you changed." },
      { topic: "Learning", brief: "Describe a time you had to learn something quickly.", full: "Tell me about a decision you made with incomplete information.", covers: "How you learned it, how fast, and what you built with it; how you reduced the risk of the decision." },
      { topic: "Pressure", brief: "Tell me about a time you had too much to do.", full: "Describe a time you missed, or nearly missed, a deadline.", covers: "How you decided what came first, who you told, and how it ended." },
      { topic: "Initiative", brief: "Describe a time you took the lead without being asked.", full: "What achievement are you proudest of, and what exactly did you do to make it happen?", covers: "What you noticed, what you started, and a result with a number if you have one." },
    ],
    advice: [
      "Prepare five stories from college, projects or internships. Most questions can be answered with one of them.",
      "Spend most of the answer on what you did and what happened. Keep the background to one sentence.",
      "Say 'I', not 'we'. The interviewer is hiring you, not your team.",
    ],
  },
  {
    slug: "project", name: "Project", longName: "Project and resume round", kind: "round", appTarget: "PROJECT",
    intro: "For a fresher, the project round is where the offer is decided. You are asked about your own work, and each answer leads to a deeper question about what you personally built.",
    topics: [
      { topic: "Overview", brief: "Walk me through one project you built.", full: "What problem does your project solve, and which part did you personally write?", covers: "One line on the problem, the main parts, then exactly which parts are yours." },
      { topic: "Technology choices", brief: "Why did you choose that technology stack?", full: "What else did you consider, and what would you choose today?", covers: "What you compared it with and the real reason you picked it, even if the reason was what your team knew." },
      { topic: "Challenges", brief: "What was the hardest problem in the project?", full: "Describe one bug that took you a long time to find. What was the cause?", covers: "One specific problem, what you tried first, and what finally worked." },
      { topic: "Data and design", brief: "How is the data stored?", full: "Describe the main tables or collections and how they relate.", covers: "The main entities, their keys and relationships, and one design decision you made." },
      { topic: "Testing and scale", brief: "How did you test it?", full: "What would break first if a thousand people used it at once?", covers: "What you tested and how; the first bottleneck and what you would add to handle it." },
      { topic: "Reflection", brief: "What would you improve with two more weeks?", full: "If you started the project again today, what would you do differently?", covers: "One concrete improvement and why, showing you understand the project's weak point." },
    ],
    advice: [
      "Go through your resume line by line. Anything written there can be asked about.",
      "If you list a number, such as 'improved speed by 40%', know how you measured it.",
      "Separate 'I built' from 'we built' before the interviewer does it for you.",
    ],
  },
];

export const BANK_SUBJECTS = BANK.filter((b) => b.kind === "subject");
export const BANK_ROUNDS = BANK.filter((b) => b.kind === "round");
export const bankPage = (slug: string) => BANK.find((b) => b.slug === slug);
