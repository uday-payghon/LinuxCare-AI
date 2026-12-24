# Linux VM verification

Use an ARM64 Linux guest on Apple Silicon. An Ubuntu or Debian guest exercises dpkg, while Fedora exercises RPM and Arch exercises Pacman. Run the agent on the guest as an ordinary user.

1. In the guest, check that Java 21, Maven, Python 3.10+, Node 20.19+ with npm and Docker Compose or PostgreSQL are available. Clone or copy the project into your user directory. Start PostgreSQL and the stack using the [README](../README.md). Use the default Spring profile to exercise PostgreSQL persistence.
2. Run the Python, Java and frontend tests, then `python3 scripts/smoke.py` with the same environment. Confirm that it reports success.
3. To open the dashboard from the Mac while the stack runs in the VM, forward the guest dashboard port over SSH.

   ```sh
   ssh -N -L 127.0.0.1:5173:127.0.0.1:5173 USER@GUEST_IP
   ```

   Open [the forwarded dashboard](http://127.0.0.1:5173). To keep the API and dashboard on the Mac and sample the VM instead, run only the Python agent in the guest and forward its port with `ssh -N -L 127.0.0.1:8765:127.0.0.1:8765 USER@GUEST_IP`. Set the same agent token in the guest and Mac environments. Use one monitor per backend database because samples are collected for a single host.
4. Compare dashboard host and resources with `uname -m`, `free -b`, `df -h /` and `ps -eo pid,pcpu,pmem,comm --sort=-pcpu`. CPU values are sampled over intervals. On a VM without configured swap, the dashboard should show no swap space reported.
5. Search for a known installed package and confirm its version against the native package manager. Filter the process table by PID, resize to a narrow viewport, change the refresh setting, and send a storage question in Assistant. Confirm the guide appears and Activity records the request.
6. Stop and restart the agent in its own terminal. Confirm that Overview reports offline, retains the last sample, then reconnects. Restart the backend with the existing PostgreSQL database and confirm that metric history and activity survive the restart. Keep the database volume to preserve the results.
