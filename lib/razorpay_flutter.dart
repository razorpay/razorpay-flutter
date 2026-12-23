import 'dart:async';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:eventify/eventify.dart';

class Razorpay {
  // Response codes from platform
  static const _CODE_PAYMENT_SUCCESS = 0;
  static const _CODE_PAYMENT_ERROR = 1;
  static const _CODE_PAYMENT_EXTERNAL_WALLET = 2;

  // Event names
  static const EVENT_PAYMENT_SUCCESS = 'payment.success';
  static const EVENT_PAYMENT_ERROR = 'payment.error';
  static const EVENT_EXTERNAL_WALLET = 'payment.external_wallet';

  // Payment error codes
  static const NETWORK_ERROR = 0;
  static const INVALID_OPTIONS = 1;
  static const PAYMENT_CANCELLED = 2;
  static const TLS_ERROR = 3;
  static const INCOMPATIBLE_PLUGIN = 4;
  static const UNKNOWN_ERROR = 100;

  static const MethodChannel _channel = MethodChannel('razorpay_flutter');
  static const EventChannel _merchantEventChannel =
      EventChannel('razorpay_flutter/merchant_events');

  // EventEmitter instance used for communication
  late EventEmitter _eventEmitter;

  // ignore: unused_field
  List<String>? _subscribedAnalyticsEvents;
  void Function(String payloadJson)? _onMerchantEvent;
  StreamSubscription<dynamic>? _merchantEventSubscription;

  /// Listeners added through [on], by event and handler, so registering the
  /// same handler again replaces it instead of delivering results twice.
  final Map<String, Map<Function, Listener>> _listeners = {};

  /// Results that arrived while no listener was registered for their event.
  final List<MapEntry<String, Map<dynamic, dynamic>>> _undelivered = [];

  Razorpay() {
    _eventEmitter = EventEmitter();
  }

  /// Subscribes to checkout analytics events. Call before [open] to receive events.
  /// [events] e.g. ['payment.*', 'checkout.initiate', 'checkout.close'].
  /// [onEvent] is invoked with raw JSON string for each matching event.
  void subscribeToAnalyticsEvents(
      List<String> events, void Function(String payloadJson) onEvent) {
    _subscribedAnalyticsEvents = List.from(events);
    _onMerchantEvent = onEvent;
    _invoke('subscribeToAnalyticsEvents', <String, dynamic>{'events': events});
    _merchantEventSubscription?.cancel();
    _merchantEventSubscription =
        _merchantEventChannel.receiveBroadcastStream().listen(
      (dynamic payload) {
        if (_onMerchantEvent != null && payload is String) {
          _onMerchantEvent!(payload);
        }
      },
      onError: (dynamic error) {
        debugPrint('[RazorpayFlutter] merchant event stream error: $error');
      },
    );
  }

  /// Opens Razorpay checkout
  void open(Map<String, dynamic> options) async {
    Map<String, dynamic> validationResult = _validateOptions(options);

    if (!validationResult['success']) {
      _handleResult({
        'type': _CODE_PAYMENT_ERROR,
        'data': {
          'code': INVALID_OPTIONS,
          'message': validationResult['message']
        }
      });
      return;
    }

    dynamic response;
    try {
      response = await _channel.invokeMethod('open', options);
    } catch (e) {
      _emit(EVENT_PAYMENT_ERROR, {
        'code': UNKNOWN_ERROR,
        'message': e is PlatformException ? (e.message ?? e.code) : '$e'
      });
      return;
    }
    // A call replaced by a newer open() gets no result.
    if (response != null) {
      _handleResult(response);
    }
  }

  /// Handles checkout response from platform
  void _handleResult(dynamic response) {
    final type = response is Map ? response['type'] : null;
    final data = response is Map ? response['data'] : null;
    final payload = data is Map ? data : <dynamic, dynamic>{};

    switch (type) {
      case _CODE_PAYMENT_SUCCESS:
        _emit(EVENT_PAYMENT_SUCCESS, payload);
        break;

      case _CODE_PAYMENT_ERROR:
        _emit(EVENT_PAYMENT_ERROR, payload);
        break;

      case _CODE_PAYMENT_EXTERNAL_WALLET:
        _emit(EVENT_EXTERNAL_WALLET, payload);
        break;

      default:
        _emit(EVENT_PAYMENT_ERROR,
            {'code': UNKNOWN_ERROR, 'message': 'An unknown error occurred.'});
    }
  }

  void _emit(String event, Map<dynamic, dynamic> data) {
    if (_eventEmitter.getListenersCount(event) == 0) {
      _undelivered.add(MapEntry(event, data));
      return;
    }
    _eventEmitter.emit(event, null, data);
  }

  void _deliverUndelivered(String event) {
    if (_eventEmitter.getListenersCount(event) == 0) {
      return;
    }
    final pending = _undelivered.where((e) => e.key == event).toList();
    _undelivered.removeWhere((e) => e.key == event);
    for (final result in pending) {
      _eventEmitter.emit(event, null, result.value);
    }
  }

  static dynamic _typedPayload(String event, Map<dynamic, dynamic> data) {
    switch (event) {
      case EVENT_PAYMENT_SUCCESS:
        return PaymentSuccessResponse.fromMap(data);
      case EVENT_PAYMENT_ERROR:
        return PaymentFailureResponse.fromMap(data);
      case EVENT_EXTERNAL_WALLET:
        return ExternalWalletResponse.fromMap(data);
      default:
        return data;
    }
  }

  /// Registers event listeners for payment events.
  ///
  /// By default the handler receives the typed response class
  /// (e.g. [PaymentSuccessResponse]). Set [rawMap] to `true` to receive the
  /// raw native response map instead. This is useful when you want to share
  /// the same handler between `razorpay_flutter` and
  /// `razorpay_flutter_customui`.
  void on(String event, Function handler, {bool rawMap = false}) {
    final listeners = _listeners.putIfAbsent(event, () => {});
    final existing = listeners.remove(handler);
    if (existing != null) {
      _eventEmitter.off(existing);
    }

    EventCallback cb = (ev, cont) {
      final data = ev.eventData as Map<dynamic, dynamic>;
      handler(rawMap ? data : _typedPayload(event, data));
    };
    listeners[handler] = _eventEmitter.on(event, null, cb);
    Future(() => _deliverUndelivered(event));
    _channel.setMethodCallHandler(_handlePlatformCall);
    _resync();
  }

  /// Clears all event listeners
  void clear() {
    _listeners.clear();
    _merchantEventSubscription?.cancel();
    _merchantEventSubscription = null;
    _onMerchantEvent = null;
    _subscribedAnalyticsEvents = null;
    _eventEmitter.clear();
  }

  /// The platform reports a result that has no [open] call waiting, for example
  /// after Android restarted the app during checkout.
  Future<void> _handlePlatformCall(MethodCall call) async {
    // Without listeners the result stays on the platform for the next on().
    if (call.method == 'replyPending' && _listeners.isNotEmpty) {
      _resync();
    }
  }

  /// Retrieves lost responses from platform
  void _resync() async {
    var response = await _invoke('resync');
    if (response is Map && response['type'] != null) {
      _handleResult(response);
      _resync();
    }
  }

  /// Calls the platform without throwing; these calls have no caller to report to.
  Future<dynamic> _invoke(String method, [dynamic arguments]) async {
    try {
      return await _channel.invokeMethod(method, arguments);
    } catch (e) {
      debugPrint('[RazorpayFlutter] $method failed: $e');
      return null;
    }
  }

  /// Validate payment options
  static Map<String, dynamic> _validateOptions(Map<String, dynamic> options) {
    var key = options['key'];
    if (key == null) {
      return {
        'success': false,
        'message': 'Key is required. Please check if key is present in options.'
      };
    }
    return {'success': true};
  }
}

class PaymentSuccessResponse {
  String? paymentId;
  String? orderId;
  String? signature;
  Map<dynamic, dynamic>? data;

  PaymentSuccessResponse(
      this.paymentId, this.orderId, this.signature, this.data);

  static PaymentSuccessResponse fromMap(Map<dynamic, dynamic> map) {
    String? paymentId = _asString(map["razorpay_payment_id"]);
    String? signature = _asString(map["razorpay_signature"]);
    String? orderId = _asString(map["razorpay_order_id"]);
    Map<dynamic, dynamic> data = map;
    return new PaymentSuccessResponse(paymentId, orderId, signature, data);
  }
}

class PaymentFailureResponse {
  int? code;
  String? message;
  Map<dynamic, dynamic>? error;

  PaymentFailureResponse(this.code, this.message, this.error);

  static PaymentFailureResponse fromMap(Map<dynamic, dynamic> map) {
    var rawCode = map["code"];
    var code = rawCode is int ? rawCode : null;
    var message = _asString(map["message"]);
    var rawBody = map["responseBody"];
    var responseBody = rawBody is Map<dynamic, dynamic> ? rawBody : null;
    return new PaymentFailureResponse(code, message, responseBody);
  }
}

class ExternalWalletResponse {
  String? walletName;

  ExternalWalletResponse(this.walletName);

  static ExternalWalletResponse fromMap(Map<dynamic, dynamic> map) {
    var walletName = _asString(map["external_wallet"]);
    return new ExternalWalletResponse(walletName);
  }
}

String? _asString(dynamic value) => value is String ? value : null;
