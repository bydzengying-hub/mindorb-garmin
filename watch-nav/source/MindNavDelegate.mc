import Toybox.Attention;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.Timer;
import Toybox.WatchUi;

class MindNavDelegate extends WatchUi.BehaviorDelegate {

    private var _view as MindNavView;
    private var _timer as Timer.Timer?;
    private var _inFlight as Boolean = false;
    private var _lastSeq as Number = -1;
    private var _buzzed100 as Boolean = false;
    private var _buzzed30 as Boolean = false;

    function initialize(view as MindNavView) {
        BehaviorDelegate.initialize();
        _view = view;
        var snap = MindNavStore.loadSnapshot();
        _lastSeq = snap["seq"] as Number;
        fetchNav();
        restartTimer();
    }

    function onSelect() as Boolean {
        if (_view.currentPage == 0) {
            var next = !MindNavStore.isVibeEnabled();
            MindNavStore.setVibeEnabled(next);
            if (next) {
                vibratePattern([new Attention.VibeProfile(60, 100)]);
            }
            fetchNav();
            WatchUi.requestUpdate();
            return true;
        } else {
            var cur = MindNavStore.getPollSec();
            var nextSec = (cur == 2) ? 3 : ((cur == 3) ? 5 : 2);
            MindNavStore.setPollSec(nextSec);
            restartTimer();
            WatchUi.requestUpdate();
            return true;
        }
    }

    function onNextPage() as Boolean {
        _view.currentPage = (_view.currentPage + 1) % 2;
        WatchUi.requestUpdate();
        return true;
    }

    function onPreviousPage() as Boolean {
        _view.currentPage = (_view.currentPage + 1) % 2;
        WatchUi.requestUpdate();
        return true;
    }

    function onBack() as Boolean {
        stopTimer();
        WatchUi.popView(WatchUi.SLIDE_RIGHT);
        return true;
    }

    function onPollTick() as Void {
        if (!_inFlight) {
            fetchNav();
        }
    }

    private function fetchNav() as Void {
        _inFlight = true;
        var url = MindNavStore.getNavUrl();
        var options = {
            :method => Communications.HTTP_REQUEST_METHOD_GET,
            :headers => {
                "Content-Type" => Communications.REQUEST_CONTENT_TYPE_JSON,
                "X-MindOrb-Token" => MindNavStore.getAuthToken()
            },
            :responseType => Communications.HTTP_RESPONSE_CONTENT_TYPE_JSON
        };
        try {
            Communications.makeWebRequest(url, null, options, method(:onNavResponse));
        } catch (e) {
            _inFlight = false;
            _view.connError = "请求异常";
            WatchUi.requestUpdate();
        }
    }

    function onNavResponse(responseCode as Number, data as Dictionary or String or Null) as Void {
        _inFlight = false;
        if (responseCode == 200 && data instanceof Dictionary) {
            _view.connError = "";
            var dict = data as Dictionary;
            MindNavStore.saveNavResponse(dict);

            var active = (dict.hasKey("active") && dict["active"] instanceof Boolean) ? (dict["active"] as Boolean) : false;
            var seq = (dict.hasKey("seq") && dict["seq"] instanceof Number) ? (dict["seq"] as Number) : _lastSeq;
            var maneuver = (dict.hasKey("maneuver") && dict["maneuver"] instanceof String) ? (dict["maneuver"] as String) : "idle";
            var distM = (dict.hasKey("distM") && dict["distM"] instanceof Number) ? (dict["distM"] as Number) : -1;

            if (active && seq != _lastSeq) {
                _lastSeq = seq;
                _buzzed100 = (distM > 0 && distM <= 100);
                _buzzed30 = (distM > 0 && distM <= 30);
                triggerManeuverVibration(maneuver);
            } else if (!active) {
                _lastSeq = seq;
                _buzzed100 = false;
                _buzzed30 = false;
            } else if (active && distM > 0) {
                if (!_buzzed30 && distM <= 30) {
                    _buzzed30 = true;
                    triggerManeuverVibration(maneuver);
                } else if (!_buzzed100 && distM <= 100) {
                    _buzzed100 = true;
                    triggerManeuverVibration(maneuver);
                }
            }
        } else {
            _view.connError = mapErr(responseCode);
        }
        WatchUi.requestUpdate();
    }

    private function triggerManeuverVibration(maneuver as String) as Void {
        if (!MindNavStore.isVibeEnabled()) {
            return;
        }
        if (maneuver.equals("left") || maneuver.equals("slight_left") || maneuver.equals("sharp_left")) {
            vibratePattern([new Attention.VibeProfile(75, 160)]);
        } else if (maneuver.equals("right") || maneuver.equals("slight_right") || maneuver.equals("sharp_right")) {
            vibratePattern([
                new Attention.VibeProfile(75, 90),
                new Attention.VibeProfile(0, 90),
                new Attention.VibeProfile(75, 90)
            ]);
        } else if (maneuver.equals("uturn") || maneuver.equals("roundabout")) {
            vibratePattern([new Attention.VibeProfile(90, 280)]);
        } else if (maneuver.equals("arrive")) {
            vibratePattern([
                new Attention.VibeProfile(85, 80),
                new Attention.VibeProfile(0, 70),
                new Attention.VibeProfile(85, 80),
                new Attention.VibeProfile(0, 70),
                new Attention.VibeProfile(85, 140)
            ]);
        }
    }

    private function vibratePattern(pattern as Array<Attention.VibeProfile>) as Void {
        if (Attention has :vibrate) {
            Attention.vibrate(pattern);
        }
    }

    private function restartTimer() as Void {
        stopTimer();
        var ms = MindNavStore.getPollSec() * 1000;
        var t = new Timer.Timer();
        t.start(method(:onPollTick), ms, true);
        _timer = t;
    }

    private function stopTimer() as Void {
        var t = _timer;
        if (t != null) {
            t.stop();
            _timer = null;
        }
    }

    private function mapErr(code as Number) as String {
        if (code == -104) {
            return "蓝牙未连接";
        } else if (code == -2 || code == -300) {
            return "请开手机服务";
        } else if (code == 401) {
            return "密钥不匹配";
        }
        return "离线(" + code.toString() + ")";
    }
}
