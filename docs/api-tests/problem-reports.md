# Problem reports: curl tests for the FLOG-66 and FLOG-67 DoD cases

Every DoD case of [FLOG-66](https://dominikpivka.atlassian.net/browse/FLOG-66) and
[FLOG-67](https://dominikpivka.atlassian.net/browse/FLOG-67) as one PowerShell line, run against the demo data.
Each `curl.exe` prints the response body and then `HTTP <status>`.

**Before you start:** a fresh database (`docker compose down -v; docker compose up -d`), then the BE started on
the FLOG-67 branch (demo data on, the default). Run the lines **in order**, in **one** PowerShell window: the
setup lines store the tokens and ids in variables, and later cases depend on the state earlier ones leave
behind. To run everything again, reset the database and restart the BE.

## Setup

Logs in the demo accounts. jana logs into Horská doprava, so she's switched to Demo Fleet.

```powershell
$api='http://localhost:8080'; $json='Content-Type: application/json'
```
```powershell
$petr=(irm -Method Post "$api/api/auth/login" -ContentType 'application/json' -Body '{"email":"petr@demo.fleetlog.app","password":"demo1234"}').accessToken; $eva=(irm -Method Post "$api/api/auth/login" -ContentType 'application/json' -Body '{"email":"eva@demo.fleetlog.app","password":"demo1234"}').accessToken; $tomas=(irm -Method Post "$api/api/auth/login" -ContentType 'application/json' -Body '{"email":"tomas@demo.fleetlog.app","password":"demo1234"}').accessToken
```
```powershell
$jana=(irm -Method Post "$api/api/auth/login" -ContentType 'application/json' -Body '{"email":"jana@demo.fleetlog.app","password":"demo1234"}').accessToken; $org=((irm "$api/api/me" -Headers @{Authorization="Bearer $jana"}).memberships | ? organizationName -eq 'Demo Fleet s.r.o.').organizationId; $jana=(irm -Method Post "$api/api/auth/switch-organization" -Headers @{Authorization="Bearer $jana"} -ContentType 'application/json' -Body "{`"organizationId`":`"$org`"}").accessToken
```

petr's trips by destination (`$t['Pardubice']`, ...) and the vehicles by model (`$v['Fabia']`, ...):

```powershell
$t=@{}; (irm "$api/api/trips" -Headers @{Authorization="Bearer $petr"}) | % { $t[$_.toLocation]=$_.id }; $v=@{}; (irm "$api/api/vehicles" -Headers @{Authorization="Bearer $jana"}) | % { $v[$_.model]=$_.id }; $t.Keys; $v.Keys
```

## FLOG-66: reporting a problem

**1. A Driver reports from their own Completed trip** (Praha → Brno) → `201`, `"status":"OPEN"`, the trip's vehicle (Octavia Combi), `"history":[]`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$($t['Brno'])/problem-reports" -H "Authorization: Bearer $petr" -H $json -d '{"severity":"MEDIUM","description":"The air conditioning only blows warm air"}'
```

**2. A report from a Plan approved trip** (Praha → Pardubice) → `201`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$($t['Pardubice'])/problem-reports" -H "Authorization: Bearer $petr" -H $json -d '{"severity":"LOW","description":"The left mirror is loose"}'
```

**3a. A report from a trip whose vehicle is In service** (`BR-08`) → `201`, vehicle Enyaq iV. Arrange: petr plans a trip on the Enyaq and jana approves it.

```powershell
$enyaqTrip=(irm -Method Post "$api/api/trips" -Headers @{Authorization="Bearer $petr"} -ContentType 'application/json' -Body "{`"vehicleId`":`"$($v['Enyaq iV'])`",`"dateTime`":`"$((Get-Date).ToUniversalTime().ToString('o'))`",`"fromLocation`":`"Praha`",`"toLocation`":`"Kladno`",`"purpose`":`"Test drive`"}").id; irm -Method Patch "$api/api/trips/$enyaqTrip/plan-approval" -Headers @{Authorization="Bearer $jana"} -ContentType 'application/json' -Body '{"approved":true}' | Out-Null
```
```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$enyaqTrip/problem-reports" -H "Authorization: Bearer $petr" -H $json -d '{"severity":"MEDIUM","description":"The charging flap does not open"}'
```

**3b. A report from a trip whose vehicle is Suspended** (`BR-08`) → `201`, vehicle Fabia. Arrange: a trip on the Fabia, approved, then the Fabia is suspended in the database (the API has no endpoint for that yet); the last line makes it Active again.

```powershell
$fabiaTrip=(irm -Method Post "$api/api/trips" -Headers @{Authorization="Bearer $petr"} -ContentType 'application/json' -Body "{`"vehicleId`":`"$($v['Fabia'])`",`"dateTime`":`"$((Get-Date).ToUniversalTime().ToString('o'))`",`"fromLocation`":`"Praha`",`"toLocation`":`"Mělník`",`"purpose`":`"Delivery`"}").id; irm -Method Patch "$api/api/trips/$fabiaTrip/plan-approval" -Headers @{Authorization="Bearer $jana"} -ContentType 'application/json' -Body '{"approved":true}' | Out-Null; docker compose exec postgres psql -U fleet_log -d fleet_log -c "UPDATE vehicle SET status='SUSPENDED' WHERE plate='5DF 0002'"
```
```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$fabiaTrip/problem-reports" -H "Authorization: Bearer $petr" -H $json -d '{"severity":"HIGH","description":"The handbrake does not hold on a slope"}'
```
```powershell
docker compose exec postgres psql -U fleet_log -d fleet_log -c "UPDATE vehicle SET status='ACTIVE' WHERE plate='5DF 0002'"
```

**4. A Fleet Manager reports from their own trip** → `201`, `reportedByName` Jana Nováková. Arrange: jana plans a trip on the Octavia and approves it.

```powershell
$janaTrip=(irm -Method Post "$api/api/trips" -Headers @{Authorization="Bearer $jana"} -ContentType 'application/json' -Body "{`"vehicleId`":`"$($v['Octavia Combi'])`",`"dateTime`":`"$((Get-Date).ToUniversalTime().ToString('o'))`",`"fromLocation`":`"Praha`",`"toLocation`":`"Tábor`",`"purpose`":`"Branch visit`"}").id; irm -Method Patch "$api/api/trips/$janaTrip/plan-approval" -Headers @{Authorization="Bearer $jana"} -ContentType 'application/json' -Body '{"approved":true}' | Out-Null
```
```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$janaTrip/problem-reports" -H "Authorization: Bearer $jana" -H $json -d '{"severity":"LOW","description":"A tyre pressure warning showed for a minute"}'
```

**5. A report from a Planned, Plan rejected or Cancelled trip** (`BR-19`) → `409` `TRIP_NOT_REPORTABLE`, three times

```powershell
foreach ($to in 'Plzeň','Ostrava','Beroun') { curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$($t[$to])/problem-reports" -H "Authorization: Bearer $petr" -H $json -d '{"severity":"LOW","description":"Test"}' }
```

**6. A report from someone else's trip** (jana on petr's) **or another organization's trip** (tomas from Horská doprava on petr's) → `404` `TRIP_NOT_FOUND`, twice

```powershell
foreach ($token in $jana,$tomas) { curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$($t['Pardubice'])/problem-reports" -H "Authorization: Bearer $token" -H $json -d '{"severity":"LOW","description":"Test"}' }
```

**7. Missing severity, blank description, description over 2000 characters** → `400` `VALIDATION_FAILED`, with `errors` naming `severity` / `description`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$($t['Pardubice'])/problem-reports" -H "Authorization: Bearer $petr" -H $json -d '{"description":"No severity"}'
```
```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$($t['Pardubice'])/problem-reports" -H "Authorization: Bearer $petr" -H $json -d '{"severity":"LOW","description":"   "}'
```
```powershell
$long='x'*2001; curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$($t['Pardubice'])/problem-reports" -H "Authorization: Bearer $petr" -H $json -d "{`"severity`":`"LOW`",`"description`":`"$long`"}"
```

**8. An Accountant** (eva) → `403`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X POST "$api/api/trips/$($t['Pardubice'])/problem-reports" -H "Authorization: Bearer $eva" -H $json -d '{"severity":"LOW","description":"Test"}'
```

**9. The trip's list**: newest first with the latest note (the Mladá Boleslav report has jana's note) → `200`; a Driver on someone else's trip (petr on jana's) → `404` `TRIP_NOT_FOUND`; a Fleet Manager (jana) on petr's trip → `200`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' "$api/api/trips/$($t['Mladá Boleslav'])/problem-reports" -H "Authorization: Bearer $petr"
```
```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' "$api/api/trips/$janaTrip/problem-reports" -H "Authorization: Bearer $petr"
```
```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' "$api/api/trips/$($t['Pardubice'])/problem-reports" -H "Authorization: Bearer $jana"
```

## FLOG-67: handling problem reports

Report ids by the trip's destination (`$r['Kolín']`, ...), after the FLOG-66 cases above:

```powershell
$r=@{}; (irm "$api/api/problem-reports" -Headers @{Authorization="Bearer $jana"}).reports | % { $r[$_.trip.toLocation]=$_.id }; $r.Keys
```

**1. Open → Pending with a note** (the Kolín report) → `200`, `"status":"PENDING"`, one history entry with `changedByName` Jana Nováková, `changedAt` and the note

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Kolín'])/status" -H "Authorization: Bearer $jana" -H $json -d '{"status":"PENDING","note":"Booked in at the garage for Thursday"}'
```

**2. Open → Resolved with a note** (the Praha → Brno report from FLOG-66 case 1) → `200`, `"status":"RESOLVED"`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Brno'])/status" -H "Authorization: Bearer $jana" -H $json -d '{"status":"RESOLVED","note":"The air conditioning was refilled"}'
```

**3. Pending → Pending with a new note** (the Mladá Boleslav report, `BR-18`) → `200`, two history entries

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Mladá Boleslav'])/status" -H "Authorization: Bearer $jana" -H $json -d '{"status":"PENDING","note":"The garage needs one more day"}'
```

**4. Pending → Resolved** (the Kolín report, Pending since case 1) → `200`, `latestNote` is the resolving note

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Kolín'])/status" -H "Authorization: Bearer $jana" -H $json -d '{"status":"RESOLVED","note":"New brake pads and discs are on"}'
```

**5. Any change to a Resolved report** (the Brno → Praha one, `BR-18`) → `409` `PROBLEM_REPORT_RESOLVED`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Praha'])/status" -H "Authorization: Bearer $jana" -H $json -d '{"status":"PENDING","note":"Once more"}'
```

**6. Target status Open** (`BR-18`) → `409` `STATUS_CHANGE_NOT_ALLOWED`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Mladá Boleslav'])/status" -H "Authorization: Bearer $jana" -H $json -d '{"status":"OPEN","note":"Reopening"}'
```

**7. Missing or blank note** (`BR-17`) → `400` `VALIDATION_FAILED`, `errors` naming `note`, twice

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Pardubice'])/status" -H "Authorization: Bearer $jana" -H $json -d '{"status":"PENDING"}'
```
```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Pardubice'])/status" -H "Authorization: Bearer $jana" -H $json -d '{"status":"PENDING","note":"   "}'
```

**8. The list with `status=OPEN`** → only Open reports, newest first; `counts` the same as without the filter

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' "$api/api/problem-reports?status=OPEN" -H "Authorization: Bearer $jana"
```
```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' "$api/api/problem-reports" -H "Authorization: Bearer $jana"
```

**9. Another organization**: tomas (Fleet Manager of Horská doprava) gets an empty list with zero counts; the detail of an unknown report and of Demo Fleet's report → `404` `PROBLEM_REPORT_NOT_FOUND`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' "$api/api/problem-reports" -H "Authorization: Bearer $tomas"
```
```powershell
foreach ($id in [guid]::NewGuid(), $r['Kolín']) { curl.exe -s -w '\nHTTP %{http_code}\n' "$api/api/problem-reports/$id" -H "Authorization: Bearer $tomas" }
```

The detail itself, for comparison (jana, the Kolín report with both history entries) → `200`

```powershell
curl.exe -s -w '\nHTTP %{http_code}\n' "$api/api/problem-reports/$($r['Kolín'])" -H "Authorization: Bearer $jana"
```

**10. A Driver (petr) or an Accountant (eva) on any of the three endpoints** → `403`, six times

```powershell
foreach ($token in $petr,$eva) { curl.exe -s -w 'HTTP %{http_code}\n' "$api/api/problem-reports" -H "Authorization: Bearer $token"; curl.exe -s -w 'HTTP %{http_code}\n' "$api/api/problem-reports/$($r['Kolín'])" -H "Authorization: Bearer $token"; curl.exe -s -w 'HTTP %{http_code}\n' -X PATCH "$api/api/problem-reports/$($r['Kolín'])/status" -H "Authorization: Bearer $token" -H $json -d '{"status":"PENDING","note":"Test"}' }
```
