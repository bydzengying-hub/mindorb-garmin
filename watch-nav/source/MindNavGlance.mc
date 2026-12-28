import Toybox.Graphics;
import Toybox.Lang;
import Toybox.WatchUi;

(:glance)
class MindNavGlanceView extends WatchUi.GlanceView {

    function initialize() {
        GlanceView.initialize();
    }

    function onUpdate(dc as Dc) as Void {
        var snap = MindNavStore.loadSnapshot();
        var active = snap["active"] as Boolean;
        var maneuver = snap["maneuver"] as String;
        var distance = snap["distance"] as String;
        var distM = snap["distM"] as Number;
        var road = snap["road"] as String;

        var h = dc.getHeight();
        var accent = MindNavStore.getColorForState(active, maneuver, distM);

        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_BLACK);
        dc.clear();

        dc.setColor(accent, Graphics.COLOR_TRANSPARENT);
        dc.fillCircle(12, (h / 2).toNumber(), 8);

        if (active) {
            var glyph = MindNavStore.getArrowGlyph(maneuver);
            var topText = glyph + " " + (distance.length() > 0 ? distance : "导航中");
            dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            dc.drawText(28, (h * 0.28).toNumber(), Graphics.FONT_XTINY, topText, Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);

            var sub = (road.length() > 10) ? (road.substring(0, 10) + "…") : road;
            dc.setColor(accent, Graphics.COLOR_TRANSPARENT);
            dc.drawText(28, (h * 0.72).toNumber(), Graphics.FONT_XTINY, sub, Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
        } else {
            dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            dc.drawText(28, (h * 0.28).toNumber(), Graphics.FONT_XTINY, "转向导航", Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
            dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
            dc.drawText(28, (h * 0.72).toNumber(), Graphics.FONT_XTINY, "待命中 · 高德/Maps", Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
        }
    }
}
