import Toybox.Application;
import Toybox.Graphics;
import Toybox.Lang;
import Toybox.SensorHistory;
import Toybox.Time;

(:background, :glance)
module MindOrbStore {

    const KEY_SCORE = "mo_score";
    const KEY_LEVEL = "mo_level";
    const KEY_BB = "mo_bb";
    const KEY_STRESS = "mo_stress";
    const KEY_REC_STATE = "mo_rec_state";
    const KEY_REC_SEC = "mo_rec_sec";
    const KEY_SESSION_ID = "mo_session_id";
    const KEY_FOCUS = "mo_focus";
    const KEY_TODOS = "mo_todos";
    const KEY_LAST_SYNC = "mo_last_sync";
    const KEY_BOOKMARKS = "mo_bookmarks";
    const KEY_OFFLINE_TAG = "mo_offline_tag";

    function getLocalPort() as Number {
        var port = 18765;
        try {
            var val = Application.Properties.getValue("localPort");
            if (val instanceof Number && val >= 1024 && val <= 65535) {
                port = val;
            }
        } catch (e) {
        }
        return port;
    }

    function getAuthToken() as String {
        var token = "mindorb-local-token";
        try {
            var val = Application.Properties.getValue("authToken");
            if (val instanceof String && val.length() > 0) {
                token = val;
            }
        } catch (e) {
        }
        return token;
    }

    function getSyncIntervalMin() as Number {
        var mins = 15;
        try {
            var val = Application.Properties.getValue("syncIntervalMin");
            if (val instanceof Number && val >= 5 && val <= 30) {
                mins = val;
            }
        } catch (e) {
        }
        return mins;
    }

    function getApiBaseUrl() as String {
        return "http://127.0.0.1:" + getLocalPort().toString() + "/api/v1";
    }

    function getColorForScore(score as Number) as Number {
        if (score >= 75) {
            return Graphics.COLOR_GREEN;
        } else if (score >= 50) {
            return Graphics.COLOR_BLUE;
        } else if (score >= 25) {
            return Graphics.COLOR_YELLOW;
        }
        return Graphics.COLOR_RED;
    }

    function getLevelLabel(score as Number) as String {
        if (score >= 75) {
            return "充沛";
        } else if (score >= 50) {
            return "平稳";
        } else if (score >= 25) {
            return "偏低";
        }
        return "预警";
    }

    function readLocalSensors() as Dictionary<String, Number> {
        var bb = -1;
        var stressAvg = -1;
        var stressMax = -1;
        var hr = -1;

        if (Toybox has :SensorHistory) {
            if (Toybox.SensorHistory has :getBodyBatteryHistory) {
                var bbIter = Toybox.SensorHistory.getBodyBatteryHistory({
                    :period => 1,
                    :order => SensorHistory.ORDER_NEWEST_FIRST
                });
                if (bbIter != null) {
                    var s = bbIter.next();
                    while (s != null) {
                        if (s.data != null) {
                            bb = (s.data as Number).toNumber();
                            break;
                        }
                        s = bbIter.next();
                    }
                }
            }

            if (Toybox.SensorHistory has :getStressHistory) {
                var stressIter = Toybox.SensorHistory.getStressHistory({
                    :period => new Time.Duration(3600),
                    :order => SensorHistory.ORDER_NEWEST_FIRST
                });
                if (stressIter != null) {
                    var sum = 0;
                    var count = 0;
                    var s = stressIter.next();
                    while (s != null && count < 20) {
                        if (s.data != null) {
                            var v = (s.data as Number).toNumber();
                            if (v >= 0) {
                                sum += v;
                                count++;
                                if (v > stressMax) {
                                    stressMax = v;
                                }
                            }
                        }
                        s = stressIter.next();
                    }
                    if (count > 0) {
                        stressAvg = (sum / count).toNumber();
                    }
                }
            }

            if (Toybox.SensorHistory has :getHeartRateHistory) {
                var hrIter = Toybox.SensorHistory.getHeartRateHistory({
                    :period => 1,
                    :order => SensorHistory.ORDER_NEWEST_FIRST
                });
                if (hrIter != null) {
                    var s = hrIter.next();
                    while (s != null) {
                        if (s.data != null) {
                            hr = (s.data as Number).toNumber();
                            break;
                        }
                        s = hrIter.next();
                    }
                }
            }
        }

        return {
            "bb" => bb,
            "stressAvg" => stressAvg,
            "stressMax" => stressMax,
            "hr" => hr
        } as Dictionary<String, Number>;
    }

    function computeFallbackScore(bb as Number, stress as Number) as Number {
        var validBb = (bb >= 0) ? bb : 60;
        var validStress = (stress >= 0) ? stress : 30;
        var raw = (0.70 * validBb + 0.30 * (100 - validStress)).toNumber();
        if (raw < 0) {
            return 0;
        }
        if (raw > 100) {
            return 100;
        }
        return raw;
    }

    function loadSnapshot() as Dictionary<String, Object> {
        var score = Application.Storage.getValue(KEY_SCORE);
        var level = Application.Storage.getValue(KEY_LEVEL);
        var bb = Application.Storage.getValue(KEY_BB);
        var stress = Application.Storage.getValue(KEY_STRESS);
        var recState = Application.Storage.getValue(KEY_REC_STATE);
        var recSec = Application.Storage.getValue(KEY_REC_SEC);
        var sessionId = Application.Storage.getValue(KEY_SESSION_ID);
        var focus = Application.Storage.getValue(KEY_FOCUS);
        var todos = Application.Storage.getValue(KEY_TODOS);
        var lastSync = Application.Storage.getValue(KEY_LAST_SYNC);
        var bookmarks = Application.Storage.getValue(KEY_BOOKMARKS);

        var safeBb = (bb instanceof Number) ? bb : -1;
        var safeStress = (stress instanceof Number) ? stress : -1;
        var safeScore = (score instanceof Number) ? score : computeFallbackScore(safeBb, safeStress);

        return {
            "score" => safeScore,
            "level" => (level instanceof String) ? level : "steady",
            "bb" => safeBb,
            "stress" => safeStress,
            "recState" => (recState instanceof String) ? recState : "idle",
            "recSec" => (recSec instanceof Number) ? recSec : 0,
            "sessionId" => (sessionId instanceof Number) ? sessionId : -1,
            "focus" => (focus instanceof String) ? focus : "按 START 速记灵感",
            "todos" => (todos instanceof Array) ? todos : ([] as Array<Object>),
            "lastSync" => (lastSync instanceof Number) ? lastSync : 0,
            "bookmarks" => (bookmarks instanceof Number) ? bookmarks : 0
        } as Dictionary<String, Object>;
    }

    function saveStatusResponse(data as Dictionary) as Void {
        if (data.hasKey("score") && data["score"] instanceof Number) {
            Application.Storage.setValue(KEY_SCORE, data["score"] as Number);
        }
        if (data.hasKey("level") && data["level"] instanceof String) {
            Application.Storage.setValue(KEY_LEVEL, data["level"] as String);
        }
        if (data.hasKey("bb") && data["bb"] instanceof Number) {
            Application.Storage.setValue(KEY_BB, data["bb"] as Number);
        }
        if (data.hasKey("stress") && data["stress"] instanceof Number) {
            Application.Storage.setValue(KEY_STRESS, data["stress"] as Number);
        }
        if (data.hasKey("recState") && data["recState"] instanceof String) {
            Application.Storage.setValue(KEY_REC_STATE, data["recState"] as String);
        }
        if (data.hasKey("recSec") && data["recSec"] instanceof Number) {
            Application.Storage.setValue(KEY_REC_SEC, data["recSec"] as Number);
        }
        if (data.hasKey("sessionId") && data["sessionId"] instanceof Number) {
            Application.Storage.setValue(KEY_SESSION_ID, data["sessionId"] as Number);
        }
        if (data.hasKey("focus") && data["focus"] instanceof String) {
            Application.Storage.setValue(KEY_FOCUS, data["focus"] as String);
        }
        if (data.hasKey("todos") && data["todos"] instanceof Array) {
            Application.Storage.setValue(KEY_TODOS, data["todos"] as Array<Application.Storage.ValueType>);
        }
        if (data.hasKey("ts") && data["ts"] instanceof Number) {
            Application.Storage.setValue(KEY_LAST_SYNC, data["ts"] as Number);
        } else {
            Application.Storage.setValue(KEY_LAST_SYNC, Time.now().value());
        }
    }
}
