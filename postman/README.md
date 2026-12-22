# ait-brayim-location · Postman tests

Import the two JSON files below in Postman. Use **Run collection**, select all requests, keep the original order and use one iteration. Leave cookies enabled. The scripts keep generated tokens and record IDs local to the run. Running individual requests with **Send** will not carry these values to the next request.

## Quick checks

Import `ait-brayim-location.Quick.postman_collection.json`. Run against the local app at `http://127.0.0.1:8082/api`. No credentials are required. The collection checks the public catalogue, input validation and protected routes without creating accounts or changing data.

## Full rental demo

Import `ait-brayim-location.Full.postman_collection.json`. It creates users, a car, reservations, a contract and simulated payments. Keep the base URL on `http://127.0.0.1:18082/api`. The isolated server uses H2 in memory and requires the project JARs built by Maven. It can run alongside the normal app.

From the project root in PowerShell, start the demo and wait for “API disponible”.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/backend.ps1 -Postman
Get-Content target/postman-demo/admin.txt
```

Use the first line for **demoAdminEmail** and the second for **demoAdminPassword** in the local values of the Full collection. Existing installations keep their initial email. Keep the password private. Leave the collection authorization and individual headers unchanged. The first request logs in as the demo administrator. Each run generates new test identities. Avoid running across midnight in Agadir because the departure must be today.

| Requests | Expected result |
|---|---|
| 01–11 | Administrator creates an agent. Public registration assigns CLIENT. Duplicate email returns 409. Restricted actions return 403. |
| 12–18 | Login token becomes an HttpOnly cookie. Refresh preserves the expiry. Logout clears the cookie. Bearer tokens remain usable separately. |
| 19–24 | Client submits a pending file. Only staff can approve it. Admin creates a vehicle at 260 MAD per day. |
| 25–32 | Two days cost 520 MAD. Invalid dates return 422, conflicts 409, another customer's cancellation 404. Cancellation releases the vehicle. |
| 33–36 | A rejected departure leaves the booking confirmed. A valid departure and return with 10 MAD damage produce a 530 MAD total. |
| 37–45 | A repeated 100 MAD payment returns the same receipt. The balance stays 430 MAD. Overpayment fails, settlement succeeds and the disabled agent loses access. |

The status in brackets in each request name is the expected result. A 401, 403, 404, 409 or 422 can be a successful test. If the first login fails, check the demo server and its own password before troubleshooting subsequent requests.

Stop only the demo processes and discard their in-memory records after testing.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/backend.ps1 -Postman -Stop
```

The original `ait-brayim-location.postman_collection.json` remains available for manual requests.
