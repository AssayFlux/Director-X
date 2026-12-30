# Director X privacy policy — draft for review

**Publication status: DRAFT. NOT APPROVED FOR PUBLICATION.** This document is the source-controlled draft referenced by the Android store metadata. It must be reconciled with the exact release build, resolved SDK inventory, deployed backend, observed network traffic, retention settings and qualified legal review before it is treated as the published policy.

## Developer and contact

Product: Director X  
Developer brand: AssayFlux  
Application ID: com.directorx.editor  
Privacy contact: [insert verified public privacy contact before publication]  
Effective date: [insert only after approval]

## Information processed

Director X processes media selected by the user, project documents, timeline edits, media metadata, captions/transcripts, thumbnails and exports to provide editing features. Core editing and AI-assisted processing are designed to run locally when the required assets are provisioned and supported by the device.

Depending on the enabled features and exact release build, the application and its service providers may also process:
- Anonymous Firebase identifiers and backend service state.
- Google Play purchase tokens, product identifiers and entitlement metadata through the billing backend.
- Secret-code redemption requests and account/device proof used by the access-control workflow.
- Diagnostics, crash or performance information if the corresponding SDK/configuration is enabled.
- Model download/update requests and limited device/app metadata when the user invokes optional provisioning.

This is a source-level inventory, not a verified statement that every category is collected. The final policy must reflect the exact release SDKs, backend fields and observed network behavior.

## Local media and AI processing

Media selected for editing is processed locally by the available editing and model runtimes where supported. SABNAM creates constrained edit plans for existing user footage and applies approved changes to the editable project. The application must not upload user media as a hidden side effect of editing or analysis. Any future feature that transmits media must be separately disclosed and require appropriate user action.

## Storage and sharing

Project data, app-managed model assets and temporary processing data may be stored in app-private storage. User exports are written to the destination selected by the user. Android backup behavior, document-provider access, service-provider sharing and all retention periods must be confirmed for the release before this section is finalized.

## Purchases and service providers

Google Play processes in-app purchases. Firebase services may provide anonymous identity, callable functions, database records and App Check. The final policy must identify the actual configured providers, data categories, purposes, retention and sharing based on deployed production settings.

## Retention and deletion

The final policy must explain how users delete local projects, app-managed media and account/service records, and identify transaction, fraud-prevention or legal records that may be retained. Do not promise immediate deletion of records that the backend or law requires to retain. Confirm the exact account deletion workflow and all provider-side deletion propagation before publication.

## Security

Director X uses Android platform protections and application-level validation/resource controls. No absolute security guarantee is made. Do not describe source-level controls as a certified security boundary.

## Before publication

- [ ] Confirm legal developer identity and public privacy contact.
- [ ] Inspect the exact release merged manifest and resolved SDK graph.
- [ ] Capture network traffic for first launch, editing, SABNAM, model provisioning, billing, diagnostics and account deletion.
- [ ] Confirm Firebase/Play fields, providers, retention and deletion behavior.
- [ ] Verify Android backup and local deletion behavior.
- [ ] Complete qualified legal review.
- [ ] Publish at a stable, publicly accessible HTTPS URL and update store metadata if the URL changes.
- [ ] Match Play Data Safety answers to the same release artifact.

Do not publish this draft with unresolved placeholders or treat it as a completed legal policy.
