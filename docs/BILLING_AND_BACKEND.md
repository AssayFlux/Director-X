# Billing and backend operations

**Status:** source-level implementation guide. This document does not prove that the Firebase project, Play Console catalogue, IAM, RTDN or production backend is deployed or tested.

## Product catalogue

The Android source references the Google Play subscription product `directorx` with four tier base plans: `plus-monthly`, `plus-yearly`, `pro-monthly` and `pro-yearly`. The watermark-only monthly subscription is a separate product, `watermark-free-export`, with its own active monthly base plan (verify the exact base-plan ID in Play Console before release). The Plus monthly base plan is configured in Play Console at ₹69 INR per month and the Plus yearly base plan at ₹759 INR per year. The app displays localized recurring prices returned by Google Play rather than hard-coding them; verify the active prices, billing periods, India availability and offer eligibility in the live Play Console before release. The watermark-only product is separate from the Plus/Pro tier mapping and grants only watermark-free video export; it does not unlock paid editing features. The Play Console tag `weekly-pass` is metadata only, not a product or base-plan ID. Android and Firebase identify the add-on using the dedicated product ID plus this exact offer tag; Android requires the final recurring pricing phase to be `P1M`, and Firebase independently checks the purchased base plan against Google Play's live subscription catalogue for `billingPeriodDuration=P1M`; an accidentally tagged annual offer is neither presented nor granted as the monthly pass. The active base-plan ID remains whatever is configured in Play Console. The older one-time in-app product `watermark_free_export` remains only for historical restore/expiry compatibility. The configured watermark-free price is ₹33 INR for one month. New 72-hour/7-day rental offers are no longer exposed in the app. Existing one-time rental records are retained for historical entitlement/restore compatibility until expiry.

The rental is a distinct entitlement. It must not grant Plus/Pro tier, raise unrelated limits or unlock other paid features.


## Feature catalogue and plan boundaries

The Android entitlement policy currently defines these plan assignments. Plus includes Free features; Pro includes Plus and Free features.

| Free | Plus | Pro |
|---|---|---|
| Core editing and project management | Watermark-free export | Advanced export |
| Standard export with Director X watermark | Full HD export | HDR export |
| Scene detection, smart crop, auto colour | Premium effects | Batch export |
| Standard stabilisation, denoise, motion tracking | Advanced keyframes | Premium AI model access |
| Standard background removal tool, built-in AI stabilisation | Limited AI auto captions, standard Udnie style transfer, face tracking and smart reframe | Professional audio/mastering presets |
|  |  | AI upscaling, video upscaling, frame interpolation, LaMa object removal, MODNet premium matting, SAM 2.1 Tap-to-Segment, AI background replacement, SigLIP2 semantic vision and Granite 3.3 AI editing planner |
|  |  | Premium AI matting/background-removal workflows |

The separate `watermark-free-export` / `weekly-pass` subscription is an add-on for Free users. It grants only watermark-free video export and must not change the user's Free tier or unlock Plus/Pro features. The legacy one-time watermark rental is retained only for historical restore/expiry compatibility.

### Categorisation still requiring a product decision

The entitlement enum explicitly classifies its 15 feature groups, and the AI tool policy explicitly lists its 20 dispatched tool IDs. However, the following broader app areas are not represented as separate subscription entitlements in that catalogue and should remain Free until a deliberate product decision is made: project/cloud backup and archive, local project/media management, import and media compatibility, standard timeline tools and effects not listed above, accessibility and appearance options, and model/package download or installation. Downloading a model package is a technical availability requirement, not itself a paid feature; gate the premium model's use/inference, not the download progress UI, unless a separately documented quota is introduced.

Before adding another paid gate, add a named entitlement, define its minimum tier, enforce it at the feature execution/export boundary, add policy tests, and add it to the membership comparison UI. Avoid gating unrelated editing tools simply because they share a model or screen with a premium feature.


## Deep feature-to-plan audit (Alpha)

This section distinguishes enforced runtime behaviour from catalogue labels. It is based on the Android entitlement policy, AI tool dispatch, export policy, project export validation and membership UI.

### Enforced plan matrix

| Capability | Free | Plus | Pro | Enforcement/source |
|---|---|---|---|---|
| Core timeline editing, projects, ordinary effects and transitions | Included | Included | Included | Core policy; ordinary EffectType entries have no paid gate |
| Ordinary colour/filter/blur/distortion/chroma-key/speed effects | Included | Included | Included | Effect catalogue; premium colour grade is separate |
| Standard background removal | Included | Included | Included | Standard BG_REMOVAL has no matting_model flag |
| Premium AI matting/background removal | No | No | Included | ProjectEntitlementPolicy requires PRO_AI for matting_model >= 0.5 |
| Standard audio mixer/effects | Included | Included | Included | Arbitrary audio effect chains are not classified as mastering presets |
| Professional mastering presets | No | No | Included | ProjectEntitlementPolicy checks mastering preset chains |
| Advanced keyframes and speed curves | No | Included | Included | ProjectEntitlementPolicy checks clip/effect keyframes and speedCurve |
| Premium colour grading/LUT workflows | No | Included | Included | ColorGradingDelegate requires PREMIUM_EFFECTS; project export also checks colorGrade |
| Standard AI: scene detect, smart crop, auto colour, stabilize, denoise, track motion, remove_bg | Included | Included | Included | AiToolEntitlementPolicy freeTools |
| Everyday AI: auto captions, style_transfer, face_track, smart_reframe, ai_stabilize | No | Included | Included | AiToolEntitlementPolicy plusTools |
| Advanced AI: upscale, frame_interp, object_remove, video_upscale, ai_background, ai_style_transfer, bg_replace | No | No | Included | AiToolEntitlementPolicy proTools |
| Export max resolution | 720p (1280 px max dimension) | 1080p (1920 px max dimension) | Up to 8K (7680 px max dimension) | ExportTierPolicy max dimension |
| Export max frame rate | 30 fps | 60 fps | 60 fps | ExportTierPolicy |
| Codec/quality | H.264, no High quality | User-selected supported codec, High quality | User-selected supported codec, High quality | ExportTierPolicy |
| HDR preservation/export | No | No | Yes, subject to supported pipeline/device | ExportTierPolicy strips Keep HDR below Pro |
| Batch export | No | No | Yes | ExportTierPolicy.allowsBatchExport and ExportDelegate.startBatchExport |
| Audio stem export | No | No | Yes | ExportDelegate rejects non-Pro |
| Watermark-free export | No, except separate pass | Included | Included | ExportTierPolicy and watermark entitlement |
| Watermark-only monthly pass | Add-on only | Not needed | Not needed | Separate watermarkFreeExport entitlement; does not change tier |

### Exact AI tool ID boundary

- Free: `scene_detect`, `smart_crop`, `auto_color`, `stabilize`, `ai_stabilize`, `denoise`, `track_motion`, `remove_bg`.
- Plus: `auto_captions`, `style_transfer`, `face_track`, `smart_reframe`.
- Pro: `upscale`, `frame_interp`, `object_remove`, `video_upscale`, `ai_background`, `ai_style_transfer`, `bg_replace`, `tap_segment`.

Plus per-run source-duration caps are enforced at the AI dispatch boundary: captions 10 minutes, standard Udnie style transfer 2 minutes, face tracking 5 minutes and smart reframe 10 minutes. Free basic tools have no subscription quota under this policy. Pro has no subscription-level duration cap; device, codec, memory and engine safety limits still apply. These are per-invocation caps, not monthly credits.

The two style-transfer entries are different features: `style_transfer` is Plus with a 2-minute per-run cap; `ai_style_transfer` is Pro. Avoid displaying them as one undifferentiated benefit. `ai_stabilize` uses the same built-in offline stabilisation path as standard `stabilize`, so it is Free rather than a paid AI upgrade.

### Resolved mismatch during this audit

The AI tools panel exposed `tap_segment` and routed it through `runAiTool`, but the entitlement allow-list did not recognise it. It therefore failed as an unknown tool before the model preflight. Alpha now classifies `tap_segment` as Pro in `AiToolEntitlementPolicy`, and the tier-policy test's expected dispatch set includes it. The membership comparison also lists Tap-to-Segment under Pro. This corrects the source mismatch; it still needs a passing Android test run.

### High-end model and worker classification

- **Pro:** Granite 3.3 2B structured AI editing planner (`GRANITE_EDIT`) and SigLIP2 W8A16 semantic vision analysis (`SIGLIP2`). Their model import/download remains a user-controlled technical setup action; inference is Pro-gated at the Android worker boundary. A missing model, failed checksum, failed device self-test or missing runtime still blocks execution.
- **Pro:** LaMa object removal, Real-ESRGAN upscaling, RIFE interpolation, MODNet premium matting, SAM 2.1 Tap-to-Segment, advanced neural style transfer and background replacement.
- **Plus:** Whisper auto captions, Udnie standard style transfer, face tracking and smart reframe, each subject to the per-run limits above.
- **Free:** bundled Whisper availability for basic speech-driven app functions, standard MediaPipe background removal, basic scene detection, smart crop, auto colour, stabilisation, denoise and motion tracking.
- **Internal system capability, not a paid editing feature:** Granite TTM-R2 memory forecasting. It is advisory to MADAM resource management and must not be marketed as Granite 3.3 editing intelligence or used as a subscription bypass.

### Planned or unavailable AI tools — not sold as active features

The requirements registry also names `stem_separation`, `generative_video`, `lip_sync`, `voice_clone` and `caption_translate`, but these entries currently have missing dependencies or no active dispatch path. They are **not included in any paid plan promise** until the runtime, provenance/rights, consent, cost controls, dispatch and tests are complete. Intended future tier: stem separation, generative video, lip-sync and voice cloning are Pro; caption translation may be Plus with an explicit per-run limit. Offline TTS remains a basic Free capability. These future assignments do not grant access today.

### Feature areas recommended to remain Free

These are present in the editor/tool catalogue but are not currently separately gated. Keep them Free unless a clear usage-cost or business reason is approved:
- Basic text, overlays, stickers, captions editing, transitions, clip trim/split/merge/duplicate, transforms, crop, speed, grouping and ordinary timeline operations.
- Ordinary effects and standard audio effects; only premium colour-grade/LUT workflows and mastering presets are paid.
- Project history, snapshots, archive/import/export, media manager, proxies, scopes, chapters, markers, project inspector and template workflows.
- Accessibility, appearance, localisation and app settings.
- Cloud backup should remain Free at a basic level. If storage becomes a real operating cost, introduce explicit storage quotas as a separately described service limit, not as a hidden editor feature gate.
- Model download/install and download progress. Gate premium model inference/use by tool entitlement; do not gate installation itself or hide download progress.

### Audit gaps and caveats

1. The membership comparison is descriptive UI, not an automatically generated entitlement catalogue. Keep it in sync with the source policies and tests.
2. Standard `EntitlementFeature.BACKGROUND_REMOVAL` is Free; premium AI matting is a separate Pro capability enforced through `PRO_AI` when `matting_model >= 0.5`. This prevents the generic background-removal label from incorrectly locking the standard tool. `ADVANCED_EXPORT`, `HDR_EXPORT` and `PREMIUM_AI_MODELS` remain broad policy descriptors rather than the primary runtime enforcement path for those capabilities. Actual enforcement is split between `ProjectEntitlementPolicy`, `ExportTierPolicy`, and `AiToolEntitlementPolicy`. An enum entry alone does not protect a feature.
3. `PREMIUM_AI_MODELS` is not a general model-catalogue gate. The current Pro boundary is enforced per dispatched AI tool ID. If future model catalogue entries are added, add explicit tool/model policy and tests before advertising them as covered.
4. The current membership comparison is hard-coded English text in the Compose source rather than Android string resources. Localise it before release and consider deriving rows from a shared typed plan catalogue to reduce drift.
5. The 8K ceiling is 7680 pixels on the longest dimension and is a policy maximum, not a promise that every Android device can encode 8K or HDR. Keep device capability messaging visible.
6. The watermark pass is shown only for Free users in Membership settings; the export dialog has the separate Subscribe and “I’ll try next time” choices. “I’ll try next time” is an export-dialog dismissal, not a subscription-setting action.
7. The feature policy tests cover tier mapping and selected project/export paths, but a full feature inventory test should compare all tool IDs in the UI dispatch tables with the policy and ensure every paid menu action reaches a gate before execution.

### Recommended plan design

Keep Free useful and complete for normal short-form editing. Plus should be the strong creator tier: remove the watermark, provide 1080p/60 fps and meaningful everyday AI/colour/keyframe upgrades. Pro should be the professional tier: 8K/HDR where supported, batch/stems/mastering and compute-heavy advanced AI. Keep the ₹33 watermark pass narrowly scoped to watermark removal and never treat it as Plus. Add usage quotas only where actual backend/cloud/model operating costs justify them, and make those quotas visible before a user reaches them.

## Purchase trust boundary

The client initiates purchase and submits purchase evidence. The backend verifies subscription tokens through the Android Publisher API and checks exact product/base-plan, purchase state, customer binding, acknowledgement and refund/void status. Legacy one-time rental records remain read-only compatibility. Client callbacks, cached state and local UI flags must never independently grant durable entitlements.

Real-time developer notifications are signals, not proof. Re-fetch the purchase from the Developer API before changing customer entitlements. Use the Google Play line-item expiry for monthly watermark subscription access, not the device clock.

## Firebase responsibilities

The source integration uses Firebase identity and callable backend functions for account preparation and purchase verification. Before enabling paid access, verify the exact deployed Functions code, Firestore rules, App Check, runtime service identity, least-privilege IAM and logging/retention configuration.

The Android callable client reads `DIRECTORX_FIREBASE_FUNCTIONS_REGION` at build time and defaults to `us-central1`. The backend currently exports its callables in `us-central1` (`FUNCTION_REGION` in `backend/functions/src/index.ts`). Keep the protected GitHub environment secret `DIRECTORX_FIREBASE_FUNCTIONS_REGION` aligned with the deployed backend region; the signed-release and Firebase/Billing audit workflows probe `getMyEntitlements` in that region and reject an HTTP 404. Do not change the client region without deploying the backend functions in the same region.

The Functions runtime identity requires only the Android Publisher operations actually used by the deployed code, including subscription/one-time purchase lookup and the relevant acknowledgement/consumption actions. Pub/Sub permissions and RTDN subscriptions must cover subscription, voided-purchase and one-time-product notifications as applicable.

## Operational acceptance

- [ ] Verify live Play Console product/base-plan, monthly billing period, India availability and ₹33 watermark-free price.
- [ ] Verify directorx / plus-monthly is active at ₹69 INR per month and directorx / plus-yearly is active at ₹759 INR per year.
- [ ] Deploy and verify Firebase Functions and Firestore rules.
- [ ] Verify Android Publisher API access for the deployed service identity.
- [ ] Verify Pub/Sub publisher permissions and RTDN delivery.
- [ ] Verify App Check in production configuration.
- [ ] Test new purchase, duplicate/replay, restore, acknowledgement, cancellation, refund, void and expiry.
- [ ] Confirm watermark-free base plan never upgrades subscription tier and only removes the export watermark.
- [ ] Test account deletion, retention and customer binding.
- [ ] Run internal-track purchase tests with license testers.
- [ ] Archive evidence tied to the exact release source SHA.

Do not advertise subscriptions or rentals as purchasable until the deployed backend and internal-track lifecycle pass.
