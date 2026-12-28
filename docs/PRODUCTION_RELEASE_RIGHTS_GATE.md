# Production release rights approval

This machine-readable approval is maintained in [RELEASE_LEGAL_APPROVAL.json](RELEASE_LEGAL_APPROVAL.json). Its initial state is **BLOCKED**.

The signed production AAB workflow runs a fail-closed validator before packaging. The validator rejects unresolved project-license placeholders, unresolved model/asset rights, incomplete rights-holder/legal approval, an approval record not bound to the exact reviewed source parent commit, and missing approval for upstream software/SBOM, FFmpeg, model assets, in-app notices, privacy/data safety or security.

## Approval procedure

1. Complete the project terms with the rights holder's real legal identity, ownership scope, contact and jurisdiction decisions. Obtain qualified legal review.
2. Review the exact release-variant software/native/submodule inventory and all applicable upstream notices.
3. Complete artifact-level rights and attribution reviews for every model, tokenizer, voice, lexicon, dataset, font, icon and other distributed asset. Exclude any uncleared artifact from the release build or obtain documented permission.
4. Verify FFmpeg's exact source, ABI binaries, build flags and corresponding-source/relinking materials.
5. Verify the in-app notice screen against the exact release SBOM and packaged native/model assets.
6. Reconcile privacy and Play Data Safety declarations against the exact release build, SDK graph, deployed backend and observed network behavior.
7. Complete the security review and retain test/deployment evidence.
8. Commit the reviewed source to Alpha. In a separate final commit, fill the approval JSON and set approved_source_parent_commit to the exact reviewed source commit SHA (the parent of the approval commit). Do not make further source changes before dispatching the release workflow.

The approval record is a release-owner attestation, not an automatic legal opinion. Keep supporting evidence available to the release owner and counsel. Do not fabricate reviewer identities, approval dates or legal references.
