# Billing and backend operations

**Status:** source-level implementation guide. This document does not prove that the Firebase project, Play Console catalogue, IAM, RTDN or production backend is deployed or tested.

## Product catalogue

The Android source references the Google Play subscription product directorx with five base plans: plus-monthly, plus-yearly, pro-monthly, pro-yearly and watermark-free-export. The Plus monthly base plan is configured in Play Console at ₹69 INR per month and the Plus yearly base plan at ₹759 INR per year. The app displays localized recurring prices returned by Google Play rather than hard-coding them; verify the active prices, billing periods, India availability and offer eligibility in the live Play Console before release. The watermark-only base plan is separate from the Plus/Pro tier mapping and grants only watermark-free video export; it does not unlock paid editing features. Its Play Console tag (weekly-pass) is metadata only and is not used as a product or base-plan identifier. The configured watermark-free price is ₹33 INR for one month. New 72-hour/7-day rental offers are no longer exposed in the app. Existing one-time rental records are retained for historical entitlement/restore compatibility until expiry.

The rental is a distinct entitlement. It must not grant Plus/Pro tier, raise unrelated limits or unlock other paid features.


## Feature catalogue and plan boundaries

The Android entitlement policy currently defines these plan assignments. Plus includes Free features; Pro includes Plus and Free features.

| Free | Plus | Pro |
|---|---|---|
| Core editing and project management | Watermark-free export | Advanced export |
| Standard export with Director X watermark | Full HD export | HDR export |
| Scene detection, smart crop, auto colour | Premium effects | Batch export |
| Standard stabilisation, denoise, motion tracking | Advanced keyframes | Premium AI model access |
| Standard background removal tool | AI auto captions, style transfer, face tracking, smart reframe and AI stabilisation | Professional audio/mastering presets |
|  |  | AI upscaling, video upscaling, frame interpolation, object removal, AI background and background replacement |
|  |  | Premium AI matting/background-removal workflows |

The separate `watermark-free-export` base plan is an add-on for Free users. It grants only watermark-free video export and must not change the user's Free tier or unlock Plus/Pro features. The legacy one-time watermark rental is retained only for historical restore/expiry compatibility.

### Categorisation still requiring a product decision

The entitlement enum explicitly classifies its 15 feature groups, and the AI tool policy explicitly lists its 19 dispatched tool IDs. However, the following broader app areas are not represented as separate subscription entitlements in that catalogue and should remain Free until a deliberate product decision is made: project/cloud backup and archive, local project/media management, import and media compatibility, standard timeline tools and effects not listed above, accessibility and appearance options, and model/package download or installation. Downloading a model package is a technical availability requirement, not itself a paid feature; gate the premium model's use/inference, not the download progress UI, unless a separately documented quota is introduced.

Before adding another paid gate, add a named entitlement, define its minimum tier, enforce it at the feature execution/export boundary, add policy tests, and add it to the membership comparison UI. Avoid gating unrelated editing tools simply because they share a model or screen with a premium feature.

## Purchase trust boundary

The client initiates purchase and submits purchase evidence. The backend verifies subscription tokens through the Android Publisher API and checks exact product/base-plan, purchase state, customer binding, acknowledgement and refund/void status. Legacy one-time rental records remain read-only compatibility. Client callbacks, cached state and local UI flags must never independently grant durable entitlements.

Real-time developer notifications are signals, not proof. Re-fetch the purchase from the Developer API before changing customer entitlements. Use the Google Play line-item expiry for monthly watermark subscription access, not the device clock.

## Firebase responsibilities

The source integration uses Firebase identity and callable backend functions for account preparation and purchase verification. Before enabling paid access, verify the exact deployed Functions code, Firestore rules, App Check, runtime service identity, least-privilege IAM and logging/retention configuration.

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
