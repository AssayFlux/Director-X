# Director X project licensing and distribution decisions

**Recorded:** 28 December 2026  
**Branch:** Alpha  
**Status:** Owner direction recorded; legal ownership and release clearance remain unverified.

## 1. Owner-provided product direction

The project owner has instructed the engineering team to use a **mixed licensing model**:

- Director X-authored material is intended to remain proprietary.
- Third-party software, tools and assets retain the exact licences granted by their respective authors and publishers. Do not relicense upstream material as AssayFlux property.
- Preserve required copyright, licence, NOTICE, patent, source-offer, attribution and modification notices.
- Credit upstream creators accurately and maintain a dated evidence trail identifying the source URL, immutable revision/version, licence source, retrieval/review date, file hashes where applicable, and the engineering decision.
- Intended business model: Google Play distribution with in-app purchases and subscriptions; no advertising.
- Initial target platform: Google Play / Android. Apple and desktop distribution are future possibilities, not current release approvals.
- Brand attribution supplied by the owner: **AssayFlux™**. Founder attribution supplied by the owner: **Md Safarujjaman**.

This record captures the owner's product direction. It is not proof of copyright ownership, a trademark registration, an upstream permission, or legal approval.

## 2. Mixed licensing boundary

The proprietary Director X terms must apply only to material for which the relevant rights holder has authority to grant those terms. They must not override or narrow rights granted by MIT, Apache-2.0, BSD, zlib, LGPL, GPL, CC0 or any other upstream licence.

For each third-party item, determine the exact applicable licence and preserve its own terms. A library's licence does not automatically cover its model weights, datasets, voices, fonts, icons, tokenizer files or other separately published assets.

Do not describe the complete application as MIT-licensed or Apache-licensed merely because most resolved Gradle runtime components in an earlier inventory snapshot carried those labels.

## 3. Rights-holder identity and ownership are unresolved

The owner supplied the name Md Safarujjaman and the AssayFlux brand, but did not confirm:

- whether Md Safarujjaman personally owns all Director X-authored code and assets;
- whether any contributors, contractors, employers or other parties have rights in any portion;
- whether AssayFlux is a registered legal entity that owns or licenses the work;
- the legal name, contact address, governing law and venue to use in binding project terms.

Therefore, do not insert a guessed legal entity, assert sole ownership, or finalize the proprietary licence. The copyright/licensor field must remain a clearly marked placeholder pending confirmation and appropriate legal review.

## 4. Existing public repository and future privacy

The owner states that the repository is currently public and may become private later. No repository-visibility change is authorized by this record.

Changing a repository to private later does not revoke valid rights already granted to people who obtained copies while it was public. In particular, third-party permissive licences continue to operate according to their terms. Do not claim that privatization withdraws previously granted MIT/Apache or other licence rights.

Before changing visibility, preserve required public source availability or notices for any obligations that apply to distributed binaries, and review existing forks, clones, releases, package artifacts and contributor expectations.

## 5. Asset clearance policy

Keep the model and non-code assets in the engineering tree for development and investigation, as requested, but **do not automatically include an uncleared asset in a public or commercial release**.

For each model/asset record:

1. Canonical publisher/source URL and immutable revision or version.
2. Exact artifact name, file size and SHA-256.
3. Date the source, model card and licence were accessed/reviewed.
4. The exact licence text or archived evidence and its scope (code, weights, dataset, voice, tokenizer, lexicon, sidecar, etc.).
5. Commercial-use and redistribution permissions, restrictions, attribution and notice obligations.
6. Whether the item is bundled, fetched during build, downloaded at runtime, or only a gated candidate.
7. Decision: cleared, conditional, excluded from release, or unresolved; include reviewer and evidence reference.

A checksum establishes file identity, not legal permission. Where the terms remain unclear, preserve the development integration but exclude or gate the payload in release builds until the rights are established.

## 6. Release channel and product claims

The first intended distribution channel is Google Play. In-app purchases and subscriptions are intended; advertising is not intended. This is a product requirement, not proof that billing, privacy disclosures, tax, consumer terms, subscription cancellation, refund handling or Play policy checks are complete.

Apple and desktop releases require separate platform, dependency, model, signing, privacy and legal reviews. Do not imply that the Android clearance automatically covers those platforms.

## 7. Advertising and billing source check

A repository code search performed on 28 December 2026 found no matches for `play-services-ads` or `AdMob adUnitId`. This is a preliminary source search only; the merged release manifest, transitive SDK inventory, network traffic and Play Console declarations still need final verification before making an absolute no-advertising claim.

The Android source includes the Google Play Billing Library dependency and `PlayBillingRepository.kt`. The existing [Google Play Billing implementation record](GOOGLE_PLAY_BILLING_IMPLEMENTATION.md) says client/server purchase-verification source is integrated but the service is not live or release-ready: Play Console product/base-plan setup, Firebase deployment, Android Publisher IAM, RTDN and full license-tester lifecycle testing remain outstanding. Do not advertise subscriptions or in-app purchases as available until those gates pass.

## 8. Release remains blocked

The current machine-readable release approval remains **blocked**. Do not change it to approved until:

- the authorized rights holder and scope are confirmed;
- project terms are finalized and reviewed;
- exact release software/native/submodule inventory is reconciled;
- every distributed model and non-code asset has adequate rights evidence;
- FFmpeg obligations are checked against the exact binary;
- in-app notices, privacy/Data Safety and security evidence match the exact release;
- the owner and qualified reviewer complete the approval record for the exact source commit.

This document is an engineering decision record, not legal advice or a substitute for publisher permission or counsel review.
