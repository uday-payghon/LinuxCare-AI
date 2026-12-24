# CPU and memory
Keywords: cpu processor load memory ram swap slow performance oom usage high top
Start in Resources and compare the CPU and memory charts over 15 minutes. A single spike can be normal. Sustained CPU pressure alongside a rising load average points to persistent work.

In Processes, sort by CPU or memory and record the process name and PID. CPU percentages per process can exceed 100% on a multicore host. On Linux, `free -h` and `vmstat 1 5` are read-only checks. Prefer available memory and trends over the amount of completely free RAM. On macOS, use Activity Monitor’s Memory Pressure view for a second measurement.
