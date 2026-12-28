import Toybox.Graphics;
import Toybox.Lang;
import Toybox.WatchUi;

class MindNavView extends WatchUi.View {

    public var currentPage as Number = 0; // 0:大箭头HUD 1:详情与设置
    public var connError as String = "";

    function initialize() {
        View.initialize();
    }

    function onUpdate(dc as Dc) as Void {
        var cx = (dc.getWidth() / 2).toNumber();
        var snap = MindNavStore.loadSnapshot();
        var active = snap["active"] as Boolean;
        var source = snap["source"] as String;
        var maneuver = snap["maneuver"] as String;
        var distance = snap["distance"] as String;
        var distM = snap["distM"] as Number;
        var road = snap["road"] as String;
        var instr = snap["instruction"] as String;
        var eta = snap["eta"] as String;
        var vibe = MindNavStore.isVibeEnabled();
        var pollSec = MindNavStore.getPollSec();

        var accent = MindNavStore.getColorForState(active, maneuver, distM);

        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_BLACK);
        dc.clear();

        // 顶部页码小点
        drawPageDots(dc, cx, 11, currentPage, 2, accent);

        if (currentPage == 0) {
            drawHudPage(dc, cx, active, source, maneuver, distance, road, eta, vibe, accent);
        } else {
            drawDetailPage(dc, cx, active, instr, eta, vibe, pollSec, accent);
        }
    }

    private function drawHudPage(
        dc as Dc, cx as Number,
        active as Boolean, source as String, maneuver as String,
        distance as String, road as String, eta as String,
        vibe as Boolean, accent as Number
    ) as Void {
        // 顶部状态条 (安全弦宽内)
        var topText = "";
        var topColor = Graphics.COLOR_LT_GRAY;
        if (connError.length() > 0) {
            topText = connError;
            topColor = Graphics.COLOR_RED;
        } else if (active) {
            var vibeTag = vibe ? "震开" : "静音";
            topText = (source.length() > 0 ? source : "导航") + " · " + vibeTag;
            topColor = accent;
        } else {
            topText = "转向导航 · " + (vibe ? "震开" : "静音");
        }
        dc.setColor(topColor, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 23, Graphics.FONT_XTINY, topText, Graphics.TEXT_JUSTIFY_CENTER);

        // 居中超大矢量转向箭头 (cy = 82)
        if (active) {
            drawManeuverGraphic(dc, cx, 82, maneuver, accent);
        } else {
            drawStandbyCompass(dc, cx, 82);
        }

        // 距离主数字 (y = 128)
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        var distLabel = active ? (distance.length() > 0 ? distance : "行驶中") : "待命中";
        dc.drawText(cx, 128, Graphics.FONT_MEDIUM, distLabel, Graphics.TEXT_JUSTIFY_CENTER);

        // 路名 / 提示 (y = 160)
        dc.setColor(active ? Graphics.COLOR_WHITE : Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
        var roadLabel = active ? truncateStr(road, 10) : "打开高德 / Maps";
        dc.drawText(cx, 160, Graphics.FONT_XTINY, roadLabel, Graphics.TEXT_JUSTIFY_CENTER);

        // 底部 ETA 或操作提示 (y = 185, 严控弦宽防裁切)
        dc.setColor(active ? accent : Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
        var bottomText = active ? truncateStr(eta.length() > 0 ? eta : "▶ 切换震动", 12) : "▶ 刷新 / 震动";
        dc.drawText(cx, 185, Graphics.FONT_XTINY, bottomText, Graphics.TEXT_JUSTIFY_CENTER);
    }

    private function drawDetailPage(
        dc as Dc, cx as Number,
        active as Boolean, instr as String, eta as String,
        vibe as Boolean, pollSec as Number, accent as Number
    ) as Void {
        dc.setColor(accent, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 32, Graphics.FONT_SMALL, "导航详情", Graphics.TEXT_JUSTIFY_CENTER);

        var body = active ? (instr.length() > 0 ? instr : "正在导航中…") : "手机未开始导航";
        drawWrappedTwoLines(dc, cx, 72, body, Graphics.FONT_XTINY, Graphics.COLOR_WHITE);

        if (eta.length() > 0) {
            dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, 122, Graphics.FONT_XTINY, truncateStr(eta, 14), Graphics.TEXT_JUSTIFY_CENTER);
        }

        dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 148, Graphics.FONT_XTINY, "轮询: " + pollSec.toString() + "秒 | 震动: " + (vibe ? "开" : "关"), Graphics.TEXT_JUSTIFY_CENTER);

        dc.setColor(Graphics.COLOR_BLUE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 182, Graphics.FONT_XTINY, "▶ 切换轮询频率", Graphics.TEXT_JUSTIFY_CENTER);
    }

    private function drawStandbyCompass(dc as Dc, cx as Number, cy as Number) as Void {
        dc.setPenWidth(3);
        dc.setColor(Graphics.COLOR_DK_GRAY, Graphics.COLOR_TRANSPARENT);
        dc.drawCircle(cx, cy, 30);
        dc.setPenWidth(1);
        var pts = [
            [cx, cy - 22],
            [cx + 15, cy + 16],
            [cx, cy + 7],
            [cx - 15, cy + 16]
        ] as Array<[Numeric, Numeric]>;
        dc.setColor(Graphics.COLOR_BLUE, Graphics.COLOR_TRANSPARENT);
        dc.fillPolygon(pts);
    }

    private function drawManeuverGraphic(dc as Dc, cx as Number, cy as Number, maneuver as String, color as Number) as Void {
        dc.setColor(color, Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(7);

        if (maneuver.equals("left") || maneuver.equals("sharp_left")) {
            dc.drawLine(cx + 16, cy + 30, cx + 16, cy - 10);
            dc.drawLine(cx + 16, cy - 10, cx - 22, cy - 10);
            dc.setPenWidth(1);
            var headL = [
                [cx - 34, cy - 10],
                [cx - 12, cy - 28],
                [cx - 12, cy + 8]
            ] as Array<[Numeric, Numeric]>;
            dc.fillPolygon(headL);
        } else if (maneuver.equals("right") || maneuver.equals("sharp_right")) {
            dc.drawLine(cx - 16, cy + 30, cx - 16, cy - 10);
            dc.drawLine(cx - 16, cy - 10, cx + 22, cy - 10);
            dc.setPenWidth(1);
            var headR = [
                [cx + 34, cy - 10],
                [cx + 12, cy - 28],
                [cx + 12, cy + 8]
            ] as Array<[Numeric, Numeric]>;
            dc.fillPolygon(headR);
        } else if (maneuver.equals("slight_left")) {
            dc.drawLine(cx + 16, cy + 28, cx - 14, cy - 12);
            dc.setPenWidth(1);
            var headSL = [
                [cx - 26, cy - 26],
                [cx - 2, cy - 18],
                [cx - 22, cy - 2]
            ] as Array<[Numeric, Numeric]>;
            dc.fillPolygon(headSL);
        } else if (maneuver.equals("slight_right")) {
            dc.drawLine(cx - 16, cy + 28, cx + 14, cy - 12);
            dc.setPenWidth(1);
            var headSR = [
                [cx + 26, cy - 26],
                [cx + 22, cy - 2],
                [cx + 2, cy - 18]
            ] as Array<[Numeric, Numeric]>;
            dc.fillPolygon(headSR);
        } else if (maneuver.equals("uturn")) {
            dc.drawLine(cx + 18, cy + 28, cx + 18, cy - 6);
            dc.drawArc(cx, cy - 6, 18, Graphics.ARC_CLOCKWISE, 180, 0);
            dc.drawLine(cx - 18, cy - 6, cx - 18, cy + 16);
            dc.setPenWidth(1);
            var headU = [
                [cx - 18, cy + 32],
                [cx - 32, cy + 10],
                [cx - 4, cy + 10]
            ] as Array<[Numeric, Numeric]>;
            dc.fillPolygon(headU);
        } else if (maneuver.equals("roundabout")) {
            dc.drawCircle(cx, cy, 18);
            dc.drawLine(cx, cy + 18, cx, cy + 34);
            dc.drawLine(cx, cy - 18, cx, cy - 28);
            dc.setPenWidth(1);
            var headRo = [
                [cx, cy - 36],
                [cx + 12, cy - 22],
                [cx - 12, cy - 22]
            ] as Array<[Numeric, Numeric]>;
            dc.fillPolygon(headRo);
        } else if (maneuver.equals("arrive")) {
            dc.drawCircle(cx, cy, 24);
            dc.setPenWidth(1);
            dc.fillCircle(cx, cy, 10);
        } else {
            // straight
            dc.drawLine(cx, cy + 30, cx, cy - 14);
            dc.setPenWidth(1);
            var headS = [
                [cx, cy - 34],
                [cx + 18, cy - 8],
                [cx - 18, cy - 8]
            ] as Array<[Numeric, Numeric]>;
            dc.fillPolygon(headS);
        }

        dc.setPenWidth(1);
    }

    private function drawWrappedTwoLines(dc as Dc, cx as Number, y as Number, s as String, font as Graphics.FontType, color as Number) as Void {
        dc.setColor(color, Graphics.COLOR_TRANSPARENT);
        if (s.length() <= 11) {
            dc.drawText(cx, y + 8, font, s, Graphics.TEXT_JUSTIFY_CENTER);
            return;
        }
        var line1 = s.substring(0, 11);
        var rest = s.substring(11, s.length());
        var line2 = (rest != null) ? truncateStr(rest, 11) : "";
        dc.drawText(cx, y, font, line1 != null ? line1 : "", Graphics.TEXT_JUSTIFY_CENTER);
        dc.drawText(cx, y + 22, font, line2, Graphics.TEXT_JUSTIFY_CENTER);
    }

    private function drawPageDots(
        dc as Dc, cx as Number, y as Number,
        active as Number, total as Number, activeColor as Number
    ) as Void {
        var spacing = 12;
        var startX = cx - (((total - 1) * spacing) / 2).toNumber();
        for (var i = 0; i < total; i++) {
            var px = startX + i * spacing;
            if (i == active) {
                dc.setColor(activeColor, Graphics.COLOR_TRANSPARENT);
                dc.fillCircle(px, y, 3);
            } else {
                dc.setColor(Graphics.COLOR_DK_GRAY, Graphics.COLOR_TRANSPARENT);
                dc.fillCircle(px, y, 2);
            }
        }
    }

    private function truncateStr(s as String, maxChars as Number) as String {
        if (s.length() <= maxChars) {
            return s;
        }
        var cut = s.substring(0, maxChars);
        return (cut != null ? cut : s) + "…";
    }
}
