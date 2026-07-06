package CSC227;

import java.io.*;
import java.util.*;


public class CSC227pro {


 
    static final int MEMORY_LIMIT = 2048; // MB
    static final int RR_QUANTUM   = 5;    // ms

    static volatile int     currentTime        = 0;
    static volatile boolean readerDone         = false;
    static volatile boolean simulationFinished = false;
    static volatile int     usedMemory         = 0;

    // -------------------------------------------------------------
    // Shared data structures used
    // -------------------------------------------------------------
    static final Queue<PCB>        jobQueue     = new LinkedList<>();
    static final List<PCB>         readyQueue   = new ArrayList<>();
    static final List<PCB>         allProcesses = new ArrayList<>();
    static final List<GanttEntry>  ganttChart   = new ArrayList<>();

    // -------------------------------------------------------------
    // Synchronization locks
    // -------------------------------------------------------------
    static final Object jobLock     = new Object();
    static final Object readyLock   = new Object();
    static final Object memoryLock  = new Object();
    static final Object processLock = new Object();

    // -------------------------------------------------------------
    // Enumerations
    // -------------------------------------------------------------
    enum State     { NEW, READY, RUNNING, TERMINATED }
    enum Algorithm { SJF, RR, PRIORITY }

    // =========================================================
    // PCB - Process Control Block -Create a new process object and save its info
    // =========================================================
    static class PCB {
        int pid;
        int burstTime;
        int remainingTime;
        int priority;
        int originalPriority;
        int memoryRequired;

        State state = State.NEW;

        int arrivalOrder;
        int arrivalTime = 0;

        int startTime       = -1;
        int terminationTime = -1;
        int waitingTime     =  0;
        int turnaroundTime  =  0;

        int     totalReadyWait = 0;
        int     agingCounter   = 0;
        boolean starved        = false;

        boolean admitted  = false;
        boolean completed = false;

        PCB(int pid, int burstTime, int priority, int memoryRequired, int arrivalOrder) {
            this.pid              = pid;
            this.burstTime        = burstTime;
            this.remainingTime    = burstTime;
            this.priority         = priority;
            this.originalPriority = priority;
            this.memoryRequired   = memoryRequired;
            this.arrivalOrder     = arrivalOrder;
        }
    }

    // =========================================================
    // GanttEntry - one execution segment for the Gantt chart
    // =========================================================
    static class GanttEntry {
        int pid;
        int startTime;
        int endTime;
        int burstBefore;
        int burstAfter;

        GanttEntry(int pid, int startTime, int endTime, int burstBefore, int burstAfter) {
            this.pid         = pid;
            this.startTime   = startTime;
            this.endTime     = endTime;
            this.burstBefore = burstBefore;
            this.burstAfter  = burstAfter;
        }
    }

    // =========================================================
    // Thread to read processes from job.txt, creates PCBs, places them in jobQueue.
    // =========================================================
    static class ReaderThread extends Thread {
        private final String fileName;

        ReaderThread(String fileName) { this.fileName = fileName; }

     // Read processes from job.txt and adds them to the job queue
        public void run() {
            int order = 0;
            try (BufferedReader br = new BufferedReader(new FileReader(fileName))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;

                    String[] parts = line.split(";");
                    if (parts.length < 2) {
                        System.out.println("Skipping malformed line: " + line);
                        continue;
                    }
                    String[] left = parts[0].split(":");
                    if (left.length < 3) {
                        System.out.println("Skipping malformed line: " + line);
                        continue;
                    }

                    int id       = Integer.parseInt(left[0].trim());
                    int burst    = Integer.parseInt(left[1].trim());
                    int priority = Integer.parseInt(left[2].trim());
                    int mem      = Integer.parseInt(parts[1].trim());

                    if (priority < 1 || priority > 30) {
                        System.out.println("Warning: P" + id +
                                " has invalid priority " + priority +
                                ". Skipping (must be 1-30).");
                        continue;
                    }
                    if (mem > MEMORY_LIMIT) {
                        System.out.println("Warning: P" + id +
                                " requires " + mem +
                                " MB which exceeds system memory. Skipping.");
                        continue;
                    }

                    PCB p = new PCB(id, burst, priority, mem, order++);
                    synchronized (jobLock)     { jobQueue.add(p);     }
                    synchronized (processLock) { allProcesses.add(p); }
                }
            } catch (FileNotFoundException e) {
                System.out.println("Error: job.txt not found.");
            } catch (NumberFormatException e) {
                System.out.println("Error: invalid number in job.txt - " + e.getMessage());
            } catch (IOException e) {
                System.out.println("Error reading job.txt: " + e.getMessage());
            } finally {
                readerDone = true;
            }
        }
    }

    // =========================================================
    // Thread to admit processes into memory and moving them to the readyQueue
    // =========================================================
    static class AdmissionThread extends Thread {
        
     // Move process from the job queue to the ready queue if memory is available
        public void run() {
            while (true) {
                if (simulationFinished) break;

                PCB candidate = null;
                synchronized (jobLock) {
                    if (!jobQueue.isEmpty()) candidate = jobQueue.peek();
                }

                if (candidate != null) {
                    boolean admitted = false;
                    synchronized (memoryLock) {
                        if (usedMemory + candidate.memoryRequired <= MEMORY_LIMIT) {
                            synchronized (jobLock) {
                                candidate = jobQueue.poll();
                            }
                            if (candidate != null) {
                                usedMemory += candidate.memoryRequired;
                                admitted = true;
                            }
                        }
                    }

                    if (admitted) {
                    	candidate.state = CSC227pro.State.READY;
                    	candidate.admitted = true;
                        synchronized (readyLock) { readyQueue.add(candidate); }
                    }
                }

                boolean allFinished;
                synchronized (jobLock) {
                    synchronized (processLock) {
                        int completed = 0;
                        for (PCB p : allProcesses) if (p.completed) completed++;
                        allFinished = readerDone
                                   && jobQueue.isEmpty()
                                   && (completed == allProcesses.size());
                    }
                }
                if (allFinished) break;

                try { Thread.sleep(1); }
                catch (InterruptedException e) { break; }
            }
        }
    }

   
    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);

        System.out.println("======================================");
        System.out.println("      CPU Scheduling Simulator");
        System.out.println("======================================");
        System.out.println("Choose Scheduling Algorithm:");
        System.out.println("  1. Shortest Job First (SJF)");
        System.out.println("  2. Round Robin (RR) - Quantum = 5 ms");
        System.out.println("  3. Priority Scheduling (Non-Preemptive)");
        System.out.print("Enter your choice (1/2/3): ");

        int choice = in.nextInt();
        Algorithm algorithm;
        switch (choice) {
            case 1: algorithm = Algorithm.SJF;      break;
            case 2: algorithm = Algorithm.RR;       break;
            case 3: algorithm = Algorithm.PRIORITY; break;
            default:
                System.out.println("Invalid choice. Exiting.");
                in.close();
                return;
        }

        ReaderThread    reader    = new ReaderThread("job.txt");
        AdmissionThread admission = new AdmissionThread();
        reader.start();
        admission.start();

     // Wait until reader is done AND admission has loaded everything

     while (true) {
         if (!readerDone) {
             try { Thread.sleep(2); }
             catch (InterruptedException e) {
                 Thread.currentThread().interrupt(); break;
             }
             continue;
         }

         boolean nothingMoreToAdmit;
         synchronized (jobLock) {
             if (jobQueue.isEmpty()) {
                 nothingMoreToAdmit = true;
             } else {
                 PCB head = jobQueue.peek();
                 synchronized (memoryLock) {
                     // Stop waiting if next job doesn't fit (memory full)
                     nothingMoreToAdmit = (usedMemory + head.memoryRequired > MEMORY_LIMIT);
                 }
             }
         }
         if (nothingMoreToAdmit) break;

         try { Thread.sleep(2); }
         catch (InterruptedException e) {
             Thread.currentThread().interrupt(); break;
         }
     }
     

        runScheduler(algorithm);
        simulationFinished = true;

        try {
            reader.join();
            admission.join();
        } catch (InterruptedException e) {
            System.out.println("Main thread interrupted while joining.");
        }

        printResults(algorithm);
        in.close();
    }

    // =========================================================
    // Scheduler - runs and manages process execution
    // =========================================================
    static void runScheduler(Algorithm algorithm) {
        PCB current             = null;
        int quantumUsed         = 0;
        int segmentStart        = -1;
        int segmentBurstBefore  = -1;

        while (true) {
            if (allDone()) break;

            if (current == null) {
                current = selectNextProcess(algorithm);
                quantumUsed = 0;

                if (current != null) {
                    current.state = State.RUNNING;
                    if (current.startTime == -1) current.startTime = currentTime;
                    segmentStart       = currentTime;
                    segmentBurstBefore = current.remainingTime;
                }
            }

            updateWaitingAndAging(algorithm);

            if (current != null) {
                current.remainingTime--;
                quantumUsed++;
                advanceOneMs();

                if (current.remainingTime == 0) {
                    current.state           = State.TERMINATED;
                    current.terminationTime = currentTime;
                    current.turnaroundTime  = current.terminationTime - current.arrivalTime;
                    current.waitingTime     = current.turnaroundTime  - current.burstTime;
                    current.completed       = true;

                    synchronized (memoryLock) { usedMemory -= current.memoryRequired; }

                    ganttChart.add(new GanttEntry(
                            current.pid, segmentStart, currentTime,
                            segmentBurstBefore, 0));
                    current = null;

                } else if (algorithm == Algorithm.RR && quantumUsed == RR_QUANTUM) {
                    current.state = State.READY;

                    ganttChart.add(new GanttEntry(
                            current.pid, segmentStart, currentTime,
                            segmentBurstBefore, current.remainingTime));

                    synchronized (readyLock) { readyQueue.add(current); }
                    current = null;
                }
            } else {
                advanceOneMs();
            }
        }
    }

    // =========================================================
    // Selects the next process from the ready queue based on the chosen algorithm
    // =========================================================
    static PCB selectNextProcess(Algorithm algorithm) {
        synchronized (readyLock) {
            if (readyQueue.isEmpty()) return null;
            PCB selected = readyQueue.get(0);

            switch (algorithm) {
                case SJF:
                    for (PCB p : readyQueue) {
                        if (p.burstTime < selected.burstTime) {
                            selected = p;
                        } else if (p.burstTime == selected.burstTime
                                && p.arrivalOrder < selected.arrivalOrder) {
                            selected = p;
                        }
                    }
                    break;

                case RR:
                    selected = readyQueue.get(0);
                    break;

                case PRIORITY:
                    for (PCB p : readyQueue) {
                        if (p.priority < selected.priority) {
                            selected = p;
                        } else if (p.priority == selected.priority
                                && p.arrivalOrder < selected.arrivalOrder) {
                            selected = p;
                        }
                    }
                    break;
            }

            readyQueue.remove(selected);
            return selected;
        }
    }

   
    // Updates waiting time for processes and applies aging in Priority scheduling
    // Aging is applied PERIODICALLY (every 4 ms) to every process
    
    static void updateWaitingAndAging(Algorithm algorithm) {
        synchronized (readyLock) {
            int n = readyQueue.size();

            for (PCB p : readyQueue) {
                p.totalReadyWait++;
                p.agingCounter++;

                if (algorithm == Algorithm.PRIORITY) {
                    if (p.totalReadyWait > n * 5) {
                        p.starved = true;
                    }

                    if (p.agingCounter >= 4) {
                        if (p.priority > 1) p.priority--;
                        p.agingCounter = 0;
                    }
                }
            }
        }
    }

 // Increase the simulation clock by 1 ms
    
    static void advanceOneMs() {
        try { Thread.sleep(1); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        currentTime++;
    }

    // Check if all processes have completed
    static boolean allDone() {
        if (!readerDone) return false;
        synchronized (processLock) {
            if (allProcesses.isEmpty()) return true;
            for (PCB p : allProcesses) {
                if (!p.completed) return false;
            }
        }
        return true;
    }

   
    static void printResults(Algorithm algorithm) {
        System.out.println();
        System.out.println("======================================");
        System.out.println("  Algorithm: " + algorithm);
        System.out.println("======================================");

        printGanttChart();
        printProcessTable();
        printAverages();

        if (algorithm == Algorithm.PRIORITY) printStarvedProcesses();
    }

    static void printGanttChart() {
        System.out.println("\n--- Gantt Chart ---");

        StringBuilder bar   = new StringBuilder("|");
        StringBuilder times = new StringBuilder("0");

        for (GanttEntry g : ganttChart) {
            int    width = g.endTime - g.startTime;
            String label = "P" + g.pid;

            int pad   = Math.max(width, label.length() + 2);
            int left  = (pad - label.length()) / 2;
            int right = pad - label.length() - left;

            bar.append(spaces(left)).append(label).append(spaces(right)).append("|");

            String t = String.valueOf(g.endTime);
            int targetPos = bar.length() - 1;
            while (times.length() < targetPos - t.length() + 1) times.append(' ');
            times.append(t);
        }

        System.out.println(bar);
        System.out.println(times);

        System.out.println();
        System.out.printf("%-6s %-12s %-12s %-14s %-14s%n",
                "PID", "Start(ms)", "End(ms)", "Burst Before", "Burst After");
        System.out.println(repeat('-', 60));
        for (GanttEntry g : ganttChart) {
            System.out.printf("P%-5d %-12d %-12d %-14d %-14d%n",
                    g.pid, g.startTime, g.endTime, g.burstBefore, g.burstAfter);
        }
    }

    static void printProcessTable() {
        System.out.println("\n--- Process Table ---");
        System.out.printf("%-6s %-8s %-8s %-14s %-12s %-14s%n",
                "PID", "Burst", "Start", "Termination", "Waiting", "Turnaround");
        System.out.println(repeat('-', 64));

        List<PCB> sorted = new ArrayList<>();
        synchronized (processLock) { sorted.addAll(allProcesses); }
        sorted.sort(Comparator.comparingInt(p -> p.pid));

        for (PCB p : sorted) {
            System.out.printf("P%-5d %-8d %-8d %-14d %-12d %-14d%n",
                    p.pid,
                    p.burstTime,
                    p.startTime,
                    p.terminationTime,
                    p.waitingTime,
                    p.turnaroundTime);
        }
    }

    static void printAverages() {
        double totalWaiting    = 0;
        double totalTurnaround = 0;
        int    count;

        synchronized (processLock) {
            count = allProcesses.size();
            for (PCB p : allProcesses) {
                totalWaiting    += p.waitingTime;
                totalTurnaround += p.turnaroundTime;
            }
        }

        System.out.println();
        if (count > 0) {
            System.out.printf("Average Waiting Time    = %.2f ms%n", totalWaiting    / count);
            System.out.printf("Average Turnaround Time = %.2f ms%n", totalTurnaround / count);
        }
    }

    static void printStarvedProcesses() {
        System.out.println("\n--- Starvation Report ---");
        boolean found = false;
        synchronized (processLock) {
            for (PCB p : allProcesses) {
                if (p.starved) {
                    System.out.printf("P%d suffered from starvation " +
                                    "(priority changed from %d to %d via aging).%n",
                            p.pid, p.originalPriority, p.priority);
                    found = true;
                }
            }
        }
        if (!found) System.out.println("No process suffered from starvation.");
    }

    // string helpers
    static String spaces(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(' ');
        return sb.toString();
    }

    static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}