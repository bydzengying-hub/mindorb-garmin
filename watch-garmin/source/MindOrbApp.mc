import Toybox.Application;
import Toybox.Background;
import Toybox.Lang;
import Toybox.System;
import Toybox.Time;
import Toybox.WatchUi;

(:background, :glance)
class MindOrbApp extends Application.AppBase {

    function initialize() {
        AppBase.initialize();
    }

    function onStart(state as Dictionary?) as Void {
    }

    function onStop(state as Dictionary?) as Void {
    }

    (:typecheck([disableBackgroundCheck, disableGlanceCheck]))
    function getInitialView() as [WatchUi.Views] or [WatchUi.Views, WatchUi.InputDelegates] {
        registerSyncEvent();
        var view = new MindOrbView();
        var delegate = new MindOrbDelegate(view);
        return [view, delegate];
    }

    (:typecheck(disableBackgroundCheck))
    function getGlanceView() as [WatchUi.GlanceView] or [WatchUi.GlanceView, WatchUi.GlanceViewDelegate] or Null {
        registerSyncEvent();
        return [new MindOrbGlanceView()];
    }

    (:typecheck(disableGlanceCheck))
    function getServiceDelegate() as [System.ServiceDelegate] {
        return [new MindOrbBgService()];
    }

    function onBackgroundData(data as Application.PersistableType) as Void {
        if (data instanceof Dictionary) {
            MindOrbStore.saveStatusResponse(data as Dictionary);
            WatchUi.requestUpdate();
        }
    }

    private function registerSyncEvent() as Void {
        if (Toybox has :Background) {
            var intervalSec = MindOrbStore.getSyncIntervalMin() * 60;
            try {
                Background.registerForTemporalEvent(new Time.Duration(intervalSec));
            } catch (e) {
            }
        }
    }
}
