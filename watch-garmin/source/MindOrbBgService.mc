import Toybox.Application;
import Toybox.Background;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.System;
import Toybox.Time;

(:background)
class MindOrbBgService extends System.ServiceDelegate {

    private var _lastSensors as Dictionary<String, Number> = {} as Dictionary<String, Number>;

    function initialize() {
        ServiceDelegate.initialize();
    }

    function onTemporalEvent() as Void {
        _lastSensors = MindOrbStore.readLocalSensors();
        var url = MindOrbStore.getApiBaseUrl() + "/telemetry";
        var token = MindOrbStore.getAuthToken();

        var params = {
            "bb" => _lastSensors["bb"],
            "stressAvg" => _lastSensors["stressAvg"],
            "stressMax" => _lastSensors["stressMax"],
            "hr" => _lastSensors["hr"],
            "ts" => Time.now().value()
        } as Dictionary<Object, Object>;

        var options = {
            :method => Communications.HTTP_REQUEST_METHOD_POST,
            :headers => {
                "Content-Type" => Communications.REQUEST_CONTENT_TYPE_JSON,
                "X-MindOrb-Token" => token
            },
            :responseType => Communications.HTTP_RESPONSE_CONTENT_TYPE_JSON
        };

        try {
            Communications.makeWebRequest(
                url,
                params,
                options,
                method(:onTelemetryResponse)
            );
        } catch (e) {
            exitWithFallback();
        }
    }

    function onTelemetryResponse(responseCode as Number, data as Dictionary or String or Null) as Void {
        if (responseCode == 200 && data instanceof Dictionary) {
            Background.exit(data as Application.PersistableType);
            return;
        }
        exitWithFallback();
    }

    private function exitWithFallback() as Void {
        var bb = _lastSensors.hasKey("bb") ? (_lastSensors["bb"] as Number) : -1;
        var stressAvg = _lastSensors.hasKey("stressAvg") ? (_lastSensors["stressAvg"] as Number) : -1;
        var score = MindOrbStore.computeFallbackScore(bb, stressAvg);
        var fallback = {
            "localOnly" => true,
            "bb" => bb,
            "stress" => stressAvg,
            "score" => score,
            "ts" => Time.now().value()
        } as Dictionary<String, Application.PersistableType>;
        Background.exit(fallback as Application.PersistableType);
    }
}
