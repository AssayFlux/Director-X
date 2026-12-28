# Production release rights approval

This machine-readable approval is maintained in [RELEASE_LEGAL_APPROVAL.json](RELEASE_LEGAL_APPROVAL.json). Its initial state is **BLOCKED** and must remain blocked until every required approval is supported by evidence.

## Owner-approved product direction

The owner selected a mixed model: Director X-authored material is intended to remain proprietary; third-party components retain their own upstream licences. The intended first distribution channel is Google Play, with in-app purchases and subscriptions and no advertising. Apple and desktop are future targets requiring separate reviews. Brand/founder attribution supplied by the owner is AssayFlux™ / Md Safarujjaman.

The owner's direction is recorded in [PROJECT_LICENSING_DECISIONS.md](PROJECT_LICENSING_DECISIONS.md). It does not establish copyright ownership, contributor assignments, legal entity status, trademark registration, or rights to redistribute third-party assets.

## Approval procedure

1. Confirm the actual copyright holder and legal licensor, including contributor/contractor/employer rights. Do not assume the founder personally or a brand owns every file.
2. Complete the proprietary project terms with the actual legal identity, ownership scope, contact and jurisdiction decisions. Ensure they are compatible with the intended commercial app, and obtain qualified legal review.
3. Review the exact release-variant software/native/submodule inventory and all applicable upstream notices.
4. Complete artifact-level rights and attribution reviews for every model, tokenizer, voice, lexicon, dataset, font, icon and other distributed asset. Exclude any uncleared artifact from the release build or obtain documented permission.
5. Verify FFmpeg's exact source, ABI binaries, build flags and corresponding-source/relinking materials.
6. Verify the in-app notice screen against the exact release SBOM and packaged native/model assets.
7. Reconcile privacy and Play Data Safety declarations, Google Play billing/subscription disclosures, cancellation/refund handling and backend behavior against the exact release build.
8. Complete the security review and retain test/deployment evidence.
9. Commit the reviewed source to Alpha. In a separate final commit, fill the approval JSON and set approved_source_parent_commit to the exact reviewed source commit SHA (the parent of the approval commit). Do not make further source changes before dispatching the release workflow.

## Asset evidence standard

For each model or non-code asset, retain the canonical source URL, immutable revision, exact filename and SHA-256, source/licence access date, applicable licence text, redistribution and commercial-use scope, required attribution, packaging mode, and a reviewer decision. A checksum proves byte identity only. If terms remain unclear, keep the asset in development but exclude or gate it in public/commercial release builds.

## Important limits

The approval record is a release-owner attestation, not an automatic legal opinion. Do not fabricate reviewer identities, approval dates, ownership facts, legal references or publisher permissions. Repository privatization later does not revoke licences already granted to people who received copies while the repository was public. Keep the approval blocked until all supporting evidence is complete.
