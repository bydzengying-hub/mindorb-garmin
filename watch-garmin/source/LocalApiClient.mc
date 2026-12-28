import Toybox.Application;
import Toybox.Communications;
import Toybox.Lang;

class LocalApiClient {

    private var _callback as Method?;

    function initialize() {
    }

    function setCallback(cb as Method) as Void {
        _callback = cb;
    }

    function fetchStatus() as Void {
        var url = MindOrbStore.getApiBaseUrl() + "/status";
        requestJson(url, Communications.HTTP_REQUEST_METHOD_GET, null, "status");
    }

    function toggleRecord(mode as String, sensors as Dictionary<String, Number>) as Void {
        var url = MindOrbStore.getApiBaseUrl() + "/record/toggle";
        var body = {
            "action" => "toggle",
            "mode" => mode,
            "bb" => sensors["bb"],
            "stress" => sensors["stressAvg"],
            "hr" => sensors["hr"]
        } as Dictionary<Object, Object>;
        requestJson(url, Communications.HTTP_REQUEST_METHOD_POST, body, "toggle");
    }

    function sendTag(tagMode as String, sensors as Dictionary<String, Number>) as Void {
        var url = MindOrbStore.getApiBaseUrl() + "/record/toggle";
        var body = {
            "action" => "tag",
            "mode" => tagMode,
            "bb" => sensors["bb"],
            "stress" => sensors["stressAvg"],
            "hr" => sensors["hr"]
        } as Dictionary<Object, Object>;
        requestJson(url, Communications.HTTP_REQUEST_METHOD_POST, body, "tag:" + tagMode);
    }

    function sendBookmark(sessionId as Number, sensors as Dictionary<String, Number>) as Void {
        var url = MindOrbStore.getApiBaseUrl() + "/bookmark";
        var body = {
            "sessionId" => sessionId,
            "label" => "重点标记",
            "bb" => sensors["bb"],
            "stress" => sensors["stressAvg"]
        } as Dictionary<Object, Object>;
        requestJson(url, Communications.HTTP_REQUEST_METHOD_POST, body, "bookmark");
    }

    function ackCommitment(id as Number) as Void {
        var url = MindOrbStore.getApiBaseUrl() + "/commitments/" + id.toString() + "/ack";
        var body = {
            "done" => true
        } as Dictionary<Object, Object>;
        requestJson(url, Communications.HTTP_REQUEST_METHOD_POST, body, "ack");
    }

    private var _pendingOp as String = "";

    private function requestJson(
        url as String,
        httpMethod as Communications.HttpRequestMethod,
        params as Dictionary<Object, Object>?,
        opName as String
    ) as Void {
        _pendingOp = opName;
        var options = {
            :method => httpMethod,
            :headers => {
                "Content-Type" => Communications.REQUEST_CONTENT_TYPE_JSON,
                "X-MindOrb-Token" => MindOrbStore.getAuthToken()
            },
            :responseType => Communications.HTTP_RESPONSE_CONTENT_TYPE_JSON
        };

        try {
            Communications.makeWebRequest(url, params, options, method(:onHttpResponse));
        } catch (e) {
            if (_callback != null) {
                _callback.invoke(-1, null, _pendingOp, "请求异常");
            }
        }
    }

    function onHttpResponse(responseCode as Number, data as Dictionary or String or Null) as Void {
        var errMsg = mapErrorHint(responseCode);
        if (responseCode == 200 && data instanceof Dictionary) {
            var dict = data as Dictionary;
            if (dict.hasKey("score") || dict.hasKey("focus") || dict.hasKey("todos")) {
                MindOrbStore.saveStatusResponse(dict);
            }
        }
        if (_callback != null) {
            _callback.invoke(responseCode, data, _pendingOp, errMsg);
        }
    }

    static function mapErrorHint(code as Number) as String {
        if (code == 200) {
            return "";
        } else if (code == -104) {
            return "蓝牙未连接手机";
        } else if (code == -2 || code == -300) {
            return "请打开手机 MindOrb 服务";
        } else if (code == -1001) {
            return "本地通道受限";
        } else if (code == 401) {
            return "本地密钥不匹配";
        }
        return "通信失败 (" + code.toString() + ")";
    }
}
