# Licensing, attribution and notices

**Status: review required. This is an engineering inventory policy, not legal advice or legal clearance.**

## 1. Separate rights domains

Director X contains distinct rights domains: Director X-authored application/source, design and branding; third-party software source and binaries; model weights and converted artifacts; tokenizers, vocabularies, voices, lexicons, class maps and datasets; fonts, icons, images, video/audio samples and other media; build tools, submodules and generated/native artifacts. Do not apply one blanket licence to all these materials.

## 2. Preserve upstream obligations

The repository retains upstream licence texts, notices and acknowledgements under `Licences/Upstream/`, `Notices/Upstream/`, `Acknowledgements/Upstream/` and `Licences/Upstream/Submodules/`. Preserve original copyright notices, licence text, attribution, patent terms, source-offer requirements and additional third-party notices. Do not delete or rewrite upstream-owned files as part of first-party documentation maintenance.

## 3. Model and non-code assets

Review exact weights and each sidecar independently. The licence of ONNX Runtime, MediaPipe, llama.cpp or another inference engine does not automatically license the model weights loaded by that engine. Re-hosted or converted files need exact source and conversion provenance. A SHA-256 match is integrity evidence, not legal permission. Research-only, non-commercial, voice/data, unclear or conflicting terms require separate review and must block public redistribution where permission is not established.

The artifact-by-artifact decision is recorded in the [model and non-code asset rights register](MODEL_ASSET_RIGHTS_REGISTER.md). Assets marked review required must remain excluded from public production packages.

## 4. Director X project terms

The project-authored licence under `Licences/DirectorX/` is not final unless its actual rights holder, ownership scope, contributor/contractor assignments, legal identity, jurisdiction, contact details and complete user-facing terms have been verified and approved by authorized reviewers. Owner-provided AssayFlux™ brand/founder details are not independent evidence of legal-entity status, trademark registration or copyright ownership. Do not invent or infer these facts.

## 5. In-app notices

Reconcile in-app open-source notices against the exact signed release variant, resolved Gradle runtime dependencies, native libraries, submodules, vendored source and packaged non-code assets. A generated Gradle report alone does not inventory native components or model weights. For each shipped item, verify name, version/revision, licence identifier, copyright text, licence URL, source availability/offer and applicable attribution.

## 6. Release approval

`docs/RELEASE_LEGAL_APPROVAL.json` is a fail-closed production gate. Its blocked status must remain unchanged until required rights-holder and reviewer evidence is complete for the exact source commit and distribution artifact. Engineering and QA work should continue while legal evidence is assembled. Do not bypass the gate for a release.

## 7. Review checklist

- [ ] Identify the actual project licensor and rights scope.
- [ ] Resolve contributor and contractor ownership/assignment evidence.
- [ ] Inventory exact release Gradle dependencies.
- [ ] Inventory native, static, dynamic and vendored components.
- [ ] Verify FFmpeg build configuration and distribution obligations.
- [ ] Review each model weight and sidecar separately.
- [ ] Review fonts, icons, media and datasets.
- [ ] Reconcile app notices with the release artifact.
- [ ] Complete privacy, security and consumer-facing terms review.
- [ ] Obtain authorized written approvals and bind them to the exact source parent commit.
