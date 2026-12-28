import Toybox.Application;
import Toybox.Graphics;
import Toybox.Lang;

(:glance)
module MindNavStore {

    const KEY_ACTIVE = "mn_active";
    const KEY_SEQ = "mn_seq";
    const KEY_SOURCE = "mn_source";
    const KEY_MANEUVER = "mn_maneuver";
    const KEY_DISTANCE = "mn_distance";
    const KEY_DIST_M = "mn_dist_m";
    const KEY_ROAD = "mn_road";
    const KEY_INSTRUCTION = "mn_instr";
    const KEY_ETA = "mn_eta";
    const KEY_VIBE = "mn_vibe";
    const KEY_POLL_SEC = "mn_poll_sec";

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

    function getPollSec() as Number {
        var stored = Application.Storage.getValue(KEY_POLL_SEC);
        if (stored instanceof Number && stored >= 1 && stored <= 10) {
            return stored;
        }
        var secs = 2;
        try {
            var val = Application.Properties.getValue("pollSec");
            if (val instanceof Number && val >= 1 && val <= 10) {
                secs = val;
            }
        } catch (e) {
        }
        return secs;
    }

    function setPollSec(secs as Number) as Void {
        Application.Storage.setValue(KEY_POLL_SEC, secs);
    }

    function isVibeEnabled() as Boolean {
        var val = Application.Storage.getValue(KEY_VIBE);
        if (val instanceof Boolean) {
            return val;
        }
        return true;
    }

    function setVibeEnabled(enabled as Boolean) as Void {
        Application.Storage.setValue(KEY_VIBE, enabled);
    }

    function getNavUrl() as String {
        return "http://127.0.0.1:" + getLocalPort().toString() + "/api/v1/nav";
    }

    function getColorForState(active as Boolean, maneuver as String, distM as Number) as Number {
        if (!active) {
            return Graphics.COLOR_LT_GRAY;
        }
        if (maneuver.equals("arrive")) {
            return Graphics.COLOR_GREEN;
        }
        if (distM > 0 && distM <= 100) {
            return Graphics.COLOR_ORANGE;
        }
        return Graphics.COLOR_BLUE;
    }

    function getArrowGlyph(maneuver as String) as String {
        if (maneuver.equals("left") || maneuver.equals("sharp_left")) {
            return "←";
        } else if (maneuver.equals("right") || maneuver.equals("sharp_right")) {
            return "→";
        } else if (maneuver.equals("slight_left")) {
            return "↖";
        } else if (maneuver.equals("slight_right")) {
            return "↗";
        } else if (maneuver.equals("uturn")) {
            return "↶";
        } else if (maneuver.equals("roundabout")) {
            return "↻";
        } else if (maneuver.equals("arrive")) {
            return "◎";
        }
        return "↑";
    }

    function saveNavResponse(data as Dictionary) as Void {
        if (data.hasKey("active") && data["active"] instanceof Boolean) {
            Application.Storage.setValue(KEY_ACTIVE, data["active"] as Boolean);
        }
        if (data.hasKey("seq") && data["seq"] instanceof Number) {
            Application.Storage.setValue(KEY_SEQ, data["seq"] as Number);
        }
        if (data.hasKey("source") && data["source"] instanceof String) {
            Application.Storage.setValue(KEY_SOURCE, data["source"] as String);
        }
        if (data.hasKey("maneuver") && data["maneuver"] instanceof String) {
            Application.Storage.setValue(KEY_MANEUVER, data["maneuver"] as String);
        }
        if (data.hasKey("distance") && data["distance"] instanceof String) {
            Application.Storage.setValue(KEY_DISTANCE, data["distance"] as String);
        }
        if (data.hasKey("distM") && data["distM"] instanceof Number) {
            Application.Storage.setValue(KEY_DIST_M, data["distM"] as Number);
        }
        if (data.hasKey("road") && data["road"] instanceof String) {
            Application.Storage.setValue(KEY_ROAD, data["road"] as String);
        }
        if (data.hasKey("instruction") && data["instruction"] instanceof String) {
            Application.Storage.setValue(KEY_INSTRUCTION, data["instruction"] as String);
        }
        if (data.hasKey("eta") && data["eta"] instanceof String) {
            Application.Storage.setValue(KEY_ETA, data["eta"] as String);
        }
    }

    function loadSnapshot() as Dictionary<String, Object> {
        var active = Application.Storage.getValue(KEY_ACTIVE);
        var seq = Application.Storage.getValue(KEY_SEQ);
        var source = Application.Storage.getValue(KEY_SOURCE);
        var maneuver = Application.Storage.getValue(KEY_MANEUVER);
        var distance = Application.Storage.getValue(KEY_DISTANCE);
        var distM = Application.Storage.getValue(KEY_DIST_M);
        var road = Application.Storage.getValue(KEY_ROAD);
        var instr = Application.Storage.getValue(KEY_INSTRUCTION);
        var eta = Application.Storage.getValue(KEY_ETA);

        return {
            "active" => (active instanceof Boolean) ? active : false,
            "seq" => (seq instanceof Number) ? seq : 0,
            "source" => (source instanceof String) ? source : "",
            "maneuver" => (maneuver instanceof String) ? maneuver : "idle",
            "distance" => (distance instanceof String) ? distance : "",
            "distM" => (distM instanceof Number) ? distM : -1,
            "road" => (road instanceof String) ? road : "",
            "instruction" => (instr instanceof String) ? instr : "",
            "eta" => (eta instanceof String) ? eta : ""
        } as Dictionary<String, Object>;
    }
}
