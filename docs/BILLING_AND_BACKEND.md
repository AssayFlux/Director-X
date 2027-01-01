# Billing and backend operations

**Status:** source-level implementation guide. This document does not prove that the Firebase project, Play Console catalogue, IAM, RTDN or production backend is deployed or tested.

## Product catalogue

The Android source references the Google Play subscription product directorx with base plans plus-monthly, plus-yearly, pro-monthly and pro-yearly. It also references the separate watermark_free_export 72-hour watermark-free pass. Preferred Play configuration: an active rent purchase option with rentalPeriod PT72H and no delayed expiration period. Compatibility fallback: an active standard buy purchase option for the same one-time product. Google Play does not expose rent options to every account/region; the buy fallback lets Play process an ordinary one-time purchase while the backend grants exactly 72 hours from Google's purchaseCompletionTime and consumes the token after expiry. The Play checkout may label this fallback as a purchase rather than a rental. The owner must verify product ID, active purchase option, regional availability and price in the live Play Console before release.

The rental is a distinct entitlement. It must not grant Plus/Pro tier, raise unrelated limits or unlock other paid features.

## Purchase trust boundary

The client initiates purchase and submits purchase evidence. The backend verifies tokens through the Android Publisher API and checks exact product/base-plan or rental option, purchase state, customer binding, acknowledgement/consumption and refund/void status. Client callbacks, cached state and local UI flags must never independently grant durable entitlements.

Real-time developer notifications are signals, not proof. Re-fetch the purchase from the Developer API before changing customer entitlements. Use purchase completion time from Google for rental expiry, not the device clock.

## Firebase responsibilities

The source integration uses Firebase identity and callable backend functions for account preparation and purchase verification. Before enabling paid access, verify the exact deployed Functions code, Firestore rules, App Check, runtime service identity, least-privilege IAM and logging/retention configuration.

The Functions runtime identity requires only the Android Publisher operations actually used by the deployed code, including subscription/one-time purchase lookup and the relevant acknowledgement/consumption actions. Pub/Sub permissions and RTDN subscriptions must cover subscription, voided-purchase and one-time-product notifications as applicable.

## Operational acceptance

- [ ] Verify live Play Console product/base-plan/rental state.
- [ ] Deploy and verify Firebase Functions and Firestore rules.
- [ ] Verify Android Publisher API access for the deployed service identity.
- [ ] Verify Pub/Sub publisher permissions and RTDN delivery.
- [ ] Verify App Check in production configuration.
- [ ] Test new purchase, duplicate/replay, restore, acknowledgement, cancellation, refund, void and expiry.
- [ ] Confirm rental never upgrades subscription tier.
- [ ] Test account deletion, retention and customer binding.
- [ ] Run internal-track purchase tests with license testers.
- [ ] Archive evidence tied to the exact release source SHA.

Do not advertise subscriptions or rentals as purchasable until the deployed backend and internal-track lifecycle pass.
