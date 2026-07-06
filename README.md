# Multithreaded CPU Scheduling Simulator

## Overview
This project is a Java-based simulation of CPU scheduling in a single-processor operating system. It uses multithreading to simulate realistic operating system behavior and evaluates the performance of different scheduling algorithms.

## Features

- Shortest Job First (SJF)
- Round Robin (Time Quantum = 5 ms)
- Priority Scheduling with Aging
- Multithreaded simulation
- Memory-based admission control
- Gantt Chart generation
- Waiting Time and Turnaround Time calculation
- Starvation detection and reporting
- Synchronization using Java synchronized blocks

## Technologies

- Java
- Eclipse IDE
- Git & GitHub

## Project Structure

```
CSC227pro2.java          // Main simulator
job.txt                  // Input jobs
Operating Systems Report.pdf
```

## Input Format

Each line inside `job.txt` follows this format:

```
ProcessID:BurstTime:Priority:MemorySize
```

Example:

```
1:10:3:400
2:5:1:500
3:8:5:300
4:6:2:600
```

## Implemented Algorithms

- Shortest Job First (SJF)
- Round Robin (Quantum = 5 ms)
- Priority Scheduling with Aging

## Output

The simulator generates:

- Gantt Chart
- Process execution table
- Waiting Time
- Turnaround Time
- Average Waiting Time
- Average Turnaround Time
- Starvation Report

## Authors

- Layan Alomar
- Areej Alosaimi
- Ghala Alomran
- Joory Alshaalan

King Saud University  
CSC227 - Operating Systems
