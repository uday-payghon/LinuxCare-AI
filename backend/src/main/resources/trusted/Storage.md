# Storage
Keywords: storage disk filesystem files volume partition full space inode inodes capacity
Check the root filesystem and its available space in Resources. On Linux and macOS, `df -h /` is a read-only check for the root mount. On Linux, `df -i /` shows inode consumption. Confirm the affected mount before attributing growth to an application.

Use the rate of change in the chart and recent workload changes to narrow down when usage began. Review any cleanup plan separately with the system owner before modifying files.
