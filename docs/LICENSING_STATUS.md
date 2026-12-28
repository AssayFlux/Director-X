# Licensing and third-party compliance status — Alpha

**Snapshot:** 28 December 2026  
**Current branch:** `Alpha`  
**Status:** **REVIEW REQUIRED — NOT RELEASE CLEARANCE**

This is an engineering inventory, not legal advice or a legal opinion. A source repository, checksum, copied license, model card, generated SBOM or in-app notice does not independently establish redistribution or commercial-use rights.

## Engineering versus commercial distribution

**Commercial licensing is not a source-engineering or Code Quality CI gate.** Development builds, QA builds, unit tests, static analysis, integration work and repository maintenance must continue while owner/legal evidence is being assembled. The Code Quality workflow may test the licensing validator itself, but must not require a completed commercial licence or approved production-rights record.

Commercial use of each third-party component is governed by that component's actual upstream licence and any separate model/asset terms. Do not impose a blanket non-commercial restriction on upstream MIT, Apache-2.0, BSD, zlib, LGPL, GPL, CC0 or other licensed material; preserve each author's required notices and conditions. Conversely, do not assume that a permissive code licence also covers model weights, voices, fonts, datasets or other non-code assets.

The Director X-authored project terms are a separate proprietary-rights question. The current draft is not a customer-facing app EULA, subscription agreement or proof of rights ownership. It must not be presented as a final commercial licence. Any production distribution still requires the actual rights holder's authorization and evidence that every included third-party binary and asset may be distributed in the intended commercial channel. This production-only control must not be moved into ordinary engineering/QA CI or bypassed by marking unresolved rights as approved.

## 1. Owner decisions recorded

The owner has selected a **mixed licensing model**: Director X-authored material is intended to remain proprietary, while third-party software and assets retain their respective upstream licences. The owner intends Google Play distribution with in-app purchases and subscriptions and no advertising. Android/Google Play is the first target; Apple and desktop are future possibilities only.

Brand/founder attribution supplied by the owner: **AssayFlux™**, founder **Md Safarujjaman**. This is owner-provided branding information, not independent verification of legal entity status, trademark registration or copyright ownership. See [project licensing decisions](PROJECT_LICENSING_DECISIONS.md).

The owner has not confirmed sole copyright ownership, contributor/contractor assignments, or whether AssayFlux is a legal entity that owns the work. Do not infer these facts. The proprietary licence must not be finalized until the actual licensor, rights scope, contact, jurisdiction and contributor rights are confirmed and reviewed.

The existing terms in [Licences/DirectorX/LICENSE](../Licences/DirectorX/LICENSE) remain a draft. They contain non-commercial user restrictions and placeholders and are not suitable as final Google Play app terms, subscription terms or a completed commercial product agreement. They must not be represented as final legal terms.

## 2. Director X project-authored material

The intended policy is proprietary Director X-authored material plus separate upstream licences for third-party components. Part 1 of the project terms must apply only to material the actual rights holder is authorized to license. It must not narrow permissions granted by MIT, Apache-2.0, BSD, zlib, LGPL, GPL, CC0 or any other upstream licence.

Unresolved rights-holder inputs:
- actual copyright holder/licensor and legal identity;
- ownership scope and any contributor, contractor or employer rights;
- governing law and venue;
- legal contact details;
- complete project terms for app users, commercial use, subscriptions and contributions;
- legal review of terms and Google Play consumer-facing disclosures.

Do not invent these details or assert sole ownership. Do not describe the whole application as MIT/Apache licensed.

## 3. Upstream software, tools and notices

- The upstream license catalogue contains **26 project directories** under `Licences/Upstream/`, with per-project distribution notices and acknowledgements under `Notices/Upstream/` and `Acknowledgements/Upstream/`.
- `Licences/Upstream/UPSTREAM_LICENSES.md` preserves license texts and verified source paths. Preserve original upstream copyright, attribution, exceptions, patent notices and nested third-party terms in `third_party/`.
- `.gitmodules` declares seven external submodules: ONNX, libprotobuf-mutator, Emscripten SDK, Imath, minizip-ng, pybind11 and RapidJSON. The pinned submodule inventory records exact Alpha gitlink SHAs and central license/notice copies. ONNX and RapidJSON nested third-party terms still need release-level reconciliation.
- Each component's actual licence scope must be checked. A code licence does not automatically cover separately published model weights, datasets, voices, fonts, icons, tokenizers or other assets.

### Resolved Gradle runtime dependency snapshot

The last available generated `releaseRuntimeClasspath` report before the latest source corrections was produced for commit `debf5a80cdb71c628eb5178365f47c461da83fbc`:

| Measure | Result |
|---|---:|
| Resolved Gradle runtime components | 284 |
| CycloneDX components including app root | 285 |
| Native components represented by that Gradle runtime-notice report | 0 |
| Missing license metadata in those 284 records | 0 |

Declared license labels in that historical snapshot:

| License label | Components |
|---|---:|
| Apache License 2.0 | 264 |
| Android Software Development Kit License Agreement | 14 |
| MIT License | 3 |
| BSD 3-Clause License | 2 |
| Creative Commons Zero 1.0 Universal (CC0-1.0) | 1 |

This shows that most components in that particular Gradle runtime snapshot had Apache-2.0 or MIT labels. It does **not** prove the entire app is Apache/MIT licensed or clear the APK/AAB for distribution. The zero native count means that report did not enumerate native components; it does not mean the application contains no native code. Generate a fresh report for the exact release commit and reconcile it with native binaries, link inputs, submodules, vendored source and the packaged APK/AAB.

## 4. FFmpeg

The four checked-in ABI manifests record FFmpeg 9.1.git, source SHA `5815bd7d937b75fda5fc9233dfdaf8dae28d387e`, and an LGPL-only profile with GPL/version3/nonfree disabled, with six shared-library hashes per ABI. This is source provenance evidence, not signed-package attestation.

Before release, inspect the actual configure output and build manifest, preserve enabled-component notices, satisfy applicable source availability/relinking obligations, and archive the exact release source and binary hashes. Do not claim an LGPL-only release solely from intended build settings.

## 5. Model weights, tokenizer, voice and asset rights

The current Gradle build packages **17 model/sidecar payload files** into Android assets. The artifact-level [model asset rights register](MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md) records available provenance, hashes and open rights reviews.

The owner's instruction is to retain assets in the development repository and investigate their licences as far as possible, maintaining the source and review date. This does not authorize public or commercial redistribution. For each artifact, record publisher/source URL, immutable revision, file hash, date accessed, exact weight/sidecar licence, commercial and redistribution scope, attribution, packaging mode and reviewer decision.

Where rights remain unclear, keep the integration for development but exclude or gate the payload from public/commercial release builds until adequate evidence or permission exists. A checksum proves byte identity, not legal rights.

- Granite TTM-R2 remains review required under `Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md`.
- MODNet and LaMa model-weight redistribution/commercial review remains outstanding.
- SAM2 weights, MediaPipe Selfie Segmenter, Kokoro/Piper weights and voice files, token files, tokenizer, lexicon and other sidecars require artifact-specific evidence.
- Optional model downloads must be reviewed just like bundled assets.

No blanket model redistribution permission is asserted.

## 6. In-app notices, privacy and commercial distribution

The Settings → Third-party notices screen covers third-party software notices and links to the separate project terms and model rights register. Reconcile it with the exact signed variant's generated dependency inventory and packaged native/model assets before release.

The intended business model is in-app purchases and subscriptions, with no advertising. This is a product requirement, not proof that billing implementation, entitlement handling, subscription cancellation, refunds, tax, consumer disclosures, privacy policy, Data Safety declarations or backend security are release-complete.

The privacy notice and Play Data Safety worksheet remain drafts. Verify them against the exact release build, SDK graph, backend configuration and observed network behavior. Future Apple and desktop releases require separate platform-specific reviews.

## 7. Repository visibility

The owner states the repository is currently public and may make it private later. No visibility change is made by this record. Changing visibility later does not revoke valid rights already granted to people who obtained copies while it was public, and does not cancel upstream licence obligations. The checked-in model payloads are also directly accessible from the public Git repository; the signed-AAB release gate does not restrict repository downloads. Their current public exposure must be assessed separately from Play Store packaging, and unresolved rights must not be represented as cleared. See the [model asset rights register](MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md).

## 8. Release gate

The machine-readable approval in [RELEASE_LEGAL_APPROVAL.json](RELEASE_LEGAL_APPROVAL.json) remains **blocked**. Do not change it to approved until the rights holder is confirmed, project terms are legally reviewed, exact software/native/SBOM inventory is reconciled, all distributed assets have adequate rights evidence, FFmpeg obligations are checked, and in-app notices/privacy/security are verified against the exact release. The approval must bind to the exact reviewed source commit.

See [the production release rights gate](PRODUCTION_RELEASE_RIGHTS_GATE.md) and [project licensing decisions](PROJECT_LICENSING_DECISIONS.md).
