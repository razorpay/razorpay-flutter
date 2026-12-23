## Unreleased

- Registering the same handler again with `on()` no longer delivers each result twice, and each handler gets the payload shape it registered for (`rawMap`).
- A malformed reply from the platform, or a platform error from `open()`, now fires `EVENT_PAYMENT_ERROR` with `UNKNOWN_ERROR` instead of throwing. Results that arrive before their listener is registered are delivered once it is.
- `INCOMPATIBLE_PLUGIN` is now reported as `4` on Android and iOS; it was `3`, the same as `TLS_ERROR`.
- Android: each `open()` call gets its own result when checkout is opened twice, and a result that arrives after the system recreated the activity is delivered to the registered listeners.
- Android: payment errors that contain nested data or null values now fire `EVENT_PAYMENT_ERROR`.
- Android: the plugin uses a fixed Razorpay Android SDK version (`checkout` 1.6.41 with `standard-core` 1.7.23) instead of the latest one at build time.
- iOS: a checkout result is no longer lost when `open()` is called again before the first checkout finishes, and `resync` returns a result that arrived with no call waiting.
- iOS: the CocoaPods dependency on `razorpay-pod` is limited to `~> 1.5`, matching Swift Package Manager.

## 1.4.7

- Added Swift Package Manager support for iOS. The plugin now ships `ios/razorpay_flutter/Package.swift` alongside the existing podspec, so apps using either of Flutter's iOS dependency managers build without extra setup. CocoaPods integration is unchanged.

## 1.4.6

- Added opt-in `rawMap` parameter to `Razorpay.on(event, handler, {rawMap})`. When `true`, handlers receive the raw unwrapped `data` map instead of typed response objects, letting merchants share a single handler with `razorpay_flutter_customui`'s `unwrapData` opt-in. Default behavior is unchanged.

## 1.4.5

- Added null safety guards in `onPaymentError` to handle cases where `PaymentData` is null (e.g., FPX cancellation)

## 1.4.4

- Fixed crash when FPX or other payment methods return a plain-text error response instead of JSON
- `PaymentFailureResponse.error` now returns `null` gracefully instead of throwing a type cast exception

## 1.4.3

- Removed unused fluttertoast dependency

## 1.4.2

- Added analytics event subscription support
- New `subscribeToAnalyticsEvents` API for real-time checkout analytics
- EventChannel integration for streaming analytics events

## 1.4.0

- Removed mention of Registrar class in the plugin to fix `Registrar not found` issue.

## 1.3.5

- Update package_info_plus to 4.0.0 to support 3.10.1 flutter version

## 1.3.4

- Removed jcenter for android due to deprecation

## 1.3.3

- Detailed error object added in the error response

## 1.3.2

- Bug fixes and performance improvements

## 1.3.1

- Intent Redirection Vulnerability fix as per updated Google Policy

## 1.3.0

- Standardised the events
- Minor bug fixes

## 1.2.9

- Android Native Fixes and Performance Improvements.

## 1.2.7

- Updated package to support for NULL safety.

## 1.2.6

- Updated package to support for NULL safety.

## 1.2.3

- Updated Android API key version.

## 1.2.2

- Updated Podspec to use `razorpay-pod ~> 1.1.5`

## 1.2.1

- Android bug fixes.

## 1.2.0

- Android implementation fixes added.

## 1.1.4

- Android SDK changes updated

## 1.1.3

- Updated podspec for without the version so it will always point to the latest version.
- Updated changes around Module stability related to iOS and Swift.

## 1.1.2

- Updated Podspec to use `razorpay-pod ~> 1.1.4`

## 1.1.1

- Updated podspec and build.gradle to match plugin versions

## 1.1.0

- Removed alpha status

## 1.1.0-alpha

- Added `signature` and `orderId` to `PaymentSuccessResponse` for Orders API support.
- Fixed crash due to `ActivityNotFoundException`

## 1.0.0-alpha

- Initial Release
