import Toybox.Graphics;
import Toybox.Lang;
import Toybox.WatchUi;

(:glance)
class MindOrbGlanceView extends WatchUi.GlanceView {

    function initialize() {
        GlanceView.initialize();
    }

    function onUpdate(dc as Dc) as Void {
        var snap = MindOrbStore.loadSnapshot();
        var score = snap["score"] as Number;
        var bb = snap["bb"] as Number;
        var stress = snap["stress"] as Number;
        var recState = snap["recState"] as String;
        var recSec = snap["recSec"] as Number;
        var focus = snap["focus"] as String;

        var h = dc.getHeight();
        var orbColor = MindOrbStore.getColorForScore(score);

        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_BLACK);
        dc.clear();

        // 左侧双环质感心力球
        var orbX = 12;
        var orbY = (h / 2).toNumber();
        dc.setColor(orbColor, Graphics.COLOR_TRANSPARENT);
        dc.fillCircle(orbX, orbY, 7);
        dc.setPenWidth(2);
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawCircle(orbX, orbY, 10);
        dc.setPenWidth(1);

        // 第一行: 心力数值 + 电/压
        var textX = 30;
        var bbText = (bb >= 0) ? bb.toString() : "--";
        var stText = (stress >= 0) ? stress.toString() : "--";
        var topLine = "心力 " + score.toString() + "  电" + bbText + " 压" + stText;
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(textX, (h * 0.28).toNumber(), Graphics.FONT_XTINY, topLine, Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);

        // 第二行: 录音状态或 AI 焦点
        var subLine = focus;
        var subColor = Graphics.COLOR_LT_GRAY;
        if (recState.equals("quick_memo")) {
            subLine = "● 速记中 " + formatSec(recSec);
            subColor = Graphics.COLOR_RED;
        } else if (recState.equals("meeting")) {
            subLine = "● 会议中 " + formatSec(recSec);
            subColor = Graphics.COLOR_ORANGE;
        } else if (focus.length() > 11) {
            subLine = focus.substring(0, 11) + "…";
        }

        dc.setColor(subColor, Graphics.COLOR_TRANSPARENT);
        dc.drawText(textX, (h * 0.72).toNumber(), Graphics.FONT_XTINY, subLine, Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
    }

    private function formatSec(totalSec as Number) as String {
        var m = (totalSec / 60).toNumber();
        var s = (totalSec % 60).toNumber();
        var mStr = (m < 10) ? ("0" + m.toString()) : m.toString();
        var sStr = (s < 10) ? ("0" + s.toString()) : s.toString();
        return mStr + ":" + sStr;
    }
}
