import Toybox.Application;
import Toybox.Attention;
import Toybox.Lang;
import Toybox.Timer;
import Toybox.WatchUi;

class MindOrbDelegate extends WatchUi.BehaviorDelegate {

    private var _view as MindOrbView;
    private var _api as LocalApiClient;
    private var _timer as Timer.Timer?;

    private const TAG_CODES = [
        "flow",
        "drain",
        "lesson",
        "rest"
    ];

    function initialize(view as MindOrbView) {
        BehaviorDelegate.initialize();
        _view = view;
        _api = new LocalApiClient();
        _api.setCallback(method(:onApiResult));

        // 进应用立刻拉一次手机端最新状态，并尝试补发离线标签
        _view.isBusy = true;
        _api.fetchStatus();
        flushOfflineTag();
        ensureTimerRunning();
    }

    function onSelect() as Boolean {
        var snap = MindOrbStore.loadSnapshot();
        var recState = snap["recState"] as String;
        var sensors = MindOrbStore.readLocalSensors();

        if (_view.currentPage == 0) {
            // Page 1: 灵感速记优先 (60s)
            vibrateShort();
            _view.isBusy = true;
            WatchUi.requestUpdate();
            _api.toggleRecord("quick_memo", sensors);
            return true;
        } else if (_view.currentPage == 1) {
            // Page 2: 会议长录音 (进行中则弹防误触菜单)
            vibrateShort();
            if (recState.equals("meeting")) {
                openMeetingMenu(sensors);
            } else {
                _view.isBusy = true;
                WatchUi.requestUpdate();
                _api.toggleRecord("meeting", sensors);
            }
            return true;
        } else if (_view.currentPage == 2) {
            // Page 3: 勾选完成待办承诺
            var todos = snap["todos"] as Array<Object>;
            if (todos.size() > 0 && _view.selectedTodoIdx < todos.size()) {
                var item = todos[_view.selectedTodoIdx];
                if (item instanceof Dictionary && item.hasKey("id") && item["id"] instanceof Number) {
                    vibrateShort();
                    _view.isBusy = true;
                    WatchUi.requestUpdate();
                    _api.ackCommitment(item["id"] as Number);
                    return true;
                }
            }
            return true;
        } else {
            // Page 4: 一键状态打标
            vibrateShort();
            var tagCode = TAG_CODES[_view.selectedTagIdx];
            _view.isBusy = true;
            WatchUi.requestUpdate();
            _api.sendTag(tagCode, sensors);
            return true;
        }
    }

    function onNextPage() as Boolean {
        var snap = MindOrbStore.loadSnapshot();
        var todos = snap["todos"] as Array<Object>;
        if (_view.currentPage == 2 && todos.size() > 1 && _view.selectedTodoIdx < todos.size() - 1 && _view.selectedTodoIdx < 2) {
            _view.selectedTodoIdx++;
            WatchUi.requestUpdate();
            return true;
        }
        if (_view.currentPage == 3 && _view.selectedTagIdx < 3) {
            _view.selectedTagIdx++;
            WatchUi.requestUpdate();
            return true;
        }
        _view.currentPage = (_view.currentPage + 1) % 4;
        WatchUi.requestUpdate();
        return true;
    }

    function onPreviousPage() as Boolean {
        if (_view.currentPage == 2 && _view.selectedTodoIdx > 0) {
            _view.selectedTodoIdx--;
            WatchUi.requestUpdate();
            return true;
        }
        if (_view.currentPage == 3 && _view.selectedTagIdx > 0) {
            _view.selectedTagIdx--;
            WatchUi.requestUpdate();
            return true;
        }
        _view.currentPage = (_view.currentPage + 3) % 4;
        WatchUi.requestUpdate();
        return true;
    }

    function onBack() as Boolean {
        stopTimer();
        WatchUi.popView(WatchUi.SLIDE_RIGHT);
        return true;
    }

    private function openMeetingMenu(sensors as Dictionary<String, Number>) as Void {
        var menu = new WatchUi.Menu2({ :title => "会议录音中" });
        menu.addItem(new WatchUi.MenuItem("打重点标记", "记录当前时刻", :bookmark, {}));
        menu.addItem(new WatchUi.MenuItem("结束并转写", "生成摘要并删原音", :stop_meeting, {}));
        WatchUi.pushView(menu, new MeetingMenuDelegate(_api, _view, sensors), WatchUi.SLIDE_UP);
    }

    function onApiResult(
        responseCode as Number,
        data as Dictionary or String or Null,
        opName as String,
        errMsg as String
    ) as Void {
        _view.isBusy = false;

        if (responseCode == 200) {
            _view.isOffline = false;
            if (data instanceof Dictionary) {
                var dict = data as Dictionary;
                if (dict.hasKey("recState")) {
                    Application.Storage.setValue(MindOrbStore.KEY_REC_STATE, dict["recState"] as String);
                }
                if (dict.hasKey("recSec") && dict["recSec"] instanceof Number) {
                    Application.Storage.setValue(MindOrbStore.KEY_REC_SEC, dict["recSec"] as Number);
                }
                if (dict.hasKey("sessionId") && dict["sessionId"] instanceof Number) {
                    Application.Storage.setValue(MindOrbStore.KEY_SESSION_ID, dict["sessionId"] as Number);
                }
                if (dict.hasKey("count") && dict["count"] instanceof Number) {
                    Application.Storage.setValue(MindOrbStore.KEY_BOOKMARKS, dict["count"] as Number);
                }
                if (dict.hasKey("msg") && dict["msg"] instanceof String) {
                    _view.statusBanner = dict["msg"] as String;
                } else {
                    _view.statusBanner = "";
                }
            }
            if (opName.equals("ack")) {
                _api.fetchStatus();
            }
            var tagIdx = opName.find("tag:");
            if (tagIdx != null && tagIdx == 0) {
                _view.statusBanner = "已记录状态";
                Application.Storage.deleteValue(MindOrbStore.KEY_OFFLINE_TAG);
            }
        } else {
            _view.isOffline = true;
            _view.statusBanner = errMsg;
            var failTagIdx = opName.find("tag:");
            if (responseCode == -104 && failTagIdx != null && failTagIdx == 0) {
                var tagCode = opName.substring(4, opName.length());
                if (tagCode != null) {
                    Application.Storage.setValue(MindOrbStore.KEY_OFFLINE_TAG, tagCode);
                    _view.statusBanner = "已暂存，联网补发";
                }
            }
        }

        ensureTimerRunning();
        WatchUi.requestUpdate();
    }

    private function flushOfflineTag() as Void {
        var queued = Application.Storage.getValue(MindOrbStore.KEY_OFFLINE_TAG);
        if (queued instanceof String && queued.length() > 0) {
            _api.sendTag(queued, MindOrbStore.readLocalSensors());
        }
    }

    private function ensureTimerRunning() as Void {
        var snap = MindOrbStore.loadSnapshot();
        var recState = snap["recState"] as String;
        if (!recState.equals("idle")) {
            if (_timer == null) {
                var t = new Timer.Timer();
                t.start(method(:onTick), 1000, true);
                _timer = t;
            }
        } else {
            stopTimer();
        }
    }

    private function stopTimer() as Void {
        var t = _timer;
        if (t != null) {
            t.stop();
            _timer = null;
        }
    }

    function onTick() as Void {
        var snap = MindOrbStore.loadSnapshot();
        var recState = snap["recState"] as String;
        if (recState.equals("idle")) {
            stopTimer();
            return;
        }
        var sec = (snap["recSec"] as Number) + 1;
        Application.Storage.setValue(MindOrbStore.KEY_REC_SEC, sec);
        if (recState.equals("quick_memo") && sec >= 60) {
            Application.Storage.setValue(MindOrbStore.KEY_REC_STATE, "idle");
            Application.Storage.setValue(MindOrbStore.KEY_REC_SEC, 0);
            _view.statusBanner = "速记完成，AI处理中";
            vibrateShort();
            stopTimer();
            _api.fetchStatus();
        }
        WatchUi.requestUpdate();
    }

    private function vibrateShort() as Void {
        if (Attention has :vibrate) {
            Attention.vibrate([ new Attention.VibeProfile(50, 120) ]);
        }
    }
}

class MeetingMenuDelegate extends WatchUi.Menu2InputDelegate {

    private var _api as LocalApiClient;
    private var _view as MindOrbView;
    private var _sensors as Dictionary<String, Number>;

    function initialize(api as LocalApiClient, view as MindOrbView, sensors as Dictionary<String, Number>) {
        Menu2InputDelegate.initialize();
        _api = api;
        _view = view;
        _sensors = sensors;
    }

    function onSelect(item as WatchUi.MenuItem) as Void {
        var id = item.getId();
        WatchUi.popView(WatchUi.SLIDE_DOWN);
        _view.isBusy = true;
        if (id == :bookmark) {
            var snap = MindOrbStore.loadSnapshot();
            var sessionId = snap["sessionId"] as Number;
            _api.sendBookmark(sessionId, _sensors);
        } else if (id == :stop_meeting) {
            _api.toggleRecord("meeting", _sensors);
        }
        WatchUi.requestUpdate();
    }

    function onBack() as Void {
        WatchUi.popView(WatchUi.SLIDE_DOWN);
    }
}
