# Google Play Data Safety — engineering worksheet

**Status: NOT A COMPLETED PLAY CONSOLE DECLARATION.** Complete this worksheet from the exact release merged manifest, resolved SDK inventory, deployed backend, observed network traffic and current Play Console form.

| Area to investigate | Potential information | Required evidence |
|---|---|---|
| User media | Video, audio, images, project data, metadata, captions/transcripts and exports | Confirm local processing and any feature that transmits content. |
| Firebase identity | Anonymous UID and service state | Confirm exact fields, purposes, retention, sharing and deletion. |
| Billing | Purchase token, product/base plan, rental and entitlement metadata | Confirm client/server payloads, Play API verification, retention and deletion. |
| Secret-code access | Redemption request and account/device proof | Confirm stored values, hashing, retention, revocation and support process. |
| Diagnostics | Crash, performance or analytics data if configured | Inspect exact release SDKs, provider settings and user controls. |
| Model provisioning | Download request and device/app metadata | Confirm endpoints, telemetry and whether any media content is transmitted. |

This table identifies investigation areas. It does not assert that every category is collected, shared or processed by the final app.

## Release verification checklist

- [ ] Inspect exact merged release manifest and runtime permissions.
- [ ] Generate the release runtime dependency inventory and inspect SDK data behavior.
- [ ] Inspect deployed Firebase Functions, Firestore rules, App Check and relevant server logs.
- [ ] Capture traffic for first launch, project editing, SABNAM, model provisioning, billing, diagnostics and account deletion.
- [ ] Classify data as collected, shared, ephemeral, local-only or not processed.
- [ ] Confirm encryption in transit and at rest where applicable.
- [ ] Confirm retention periods, user controls and deletion propagation.
- [ ] Compare answers with the current Play Console Data Safety form.
- [ ] Obtain owner/legal approval and archive evidence tied to the exact release SHA.

Never copy assumptions from source code into Play Console as verified answers.
