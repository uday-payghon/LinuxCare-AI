# LinuxCare AI public demo candidate

This is a standalone static demo with fictional sample data. The resource charts, diagnostic finding, and guide response are included in these files. It has no credentials, server-side components, telemetry collection, API calls, or controls that can modify a system.

Preview locally:

```sh
python3 -m http.server 4180 --bind 127.0.0.1 --directory demo
```

Open [the demo](http://127.0.0.1:4180/). Toggle the charts, open Diagnostics, and follow its storage guidance into Assistant. Preview at a narrow viewport. The demo uses a content security policy that blocks outbound fetches and form submission.

For any approved public deployment, publish only the files in this directory as static assets. Keep the authenticated application, database, diagnostics, and credentials on the local installation. Confirm the deployed origin serves the demo alone before sharing its URL.
