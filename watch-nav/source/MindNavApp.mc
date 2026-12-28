import Toybox.Application;
import Toybox.Lang;
import Toybox.WatchUi;

(:glance)
class MindNavApp extends Application.AppBase {

    function initialize() {
        AppBase.initialize();
    }

    function onStart(state as Dictionary?) as Void {
    }

    function onStop(state as Dictionary?) as Void {
    }

    (:typecheck(disableGlanceCheck))
    function getInitialView() as [WatchUi.Views] or [WatchUi.Views, WatchUi.InputDelegates] {
        var view = new MindNavView();
        var delegate = new MindNavDelegate(view);
        return [view, delegate];
    }

    function getGlanceView() as [WatchUi.GlanceView] or [WatchUi.GlanceView, WatchUi.GlanceViewDelegate] or Null {
        return [new MindNavGlanceView()];
    }
}
