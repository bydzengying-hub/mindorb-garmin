import Toybox.Graphics;
import Toybox.Lang;
import Toybox.WatchUi;

class MindOrbView extends WatchUi.View {

    public var currentPage as Number = 0; // 0:主屏速记 1:会议长录 2:AI承诺 3:状态打标
    public var selectedTodoIdx as Number = 0;
    public var selectedTagIdx as Number = 0;
    public var statusBanner as String = "";
    public var isOffline as Boolean = false;
    public var isBusy as Boolean = false;

    private const TAG_LABELS = [
        "高光心流",
        "精力消耗",
        "踩坑复盘",
        "需要休息"
    ];

    function initialize() {
        View.initialize();
    }

    function onUpdate(dc as Dc) as Void {
        var w = dc.getWidth();
        var cx = (w / 2).toNumber();

        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_BLACK);
        dc.clear();

        var snap = MindOrbStore.loadSnapshot();
        var score = snap["score"] as Number;
        var bb = snap["bb"] as Number;
        var stress = snap["stress"] as Number;
        var recState = snap["recState"] as String;
        var recSec = snap["recSec"] as Number;
        var focus = snap["focus"] as String;
        var todos = snap["todos"] as Array<Object>;
        var bookmarks = snap["bookmarks"] as Number;
        var orbColor = MindOrbStore.getColorForScore(score);

        // 顶部 4 页指示点 (y = 12)
        drawPageDots(dc, cx, 12, currentPage, 4, orbColor);

        // 顶部简洁状态条 (y = 24, 与圆环顶部 y=52 保持充足间距)
        if (isBusy) {
            dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, 24, Graphics.FONT_XTINY, "同步中…", Graphics.TEXT_JUSTIFY_CENTER);
        } else if (statusBanner.length() > 0) {
            var bannerColor = isOffline ? Graphics.COLOR_RED : Graphics.COLOR_YELLOW;
            dc.setColor(bannerColor, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, 24, Graphics.FONT_XTINY, truncateStr(statusBanner, 8), Graphics.TEXT_JUSTIFY_CENTER);
        } else if (currentPage == 0) {
            dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, 24, Graphics.FONT_XTINY, "心力球", Graphics.TEXT_JUSTIFY_CENTER);
        }

        if (currentPage == 0) {
            drawPageHome(dc, cx, score, bb, stress, recState, recSec, focus, orbColor);
        } else if (currentPage == 1) {
            drawPageMeeting(dc, cx, recState, recSec, bookmarks);
        } else if (currentPage == 2) {
            drawPageCommitments(dc, cx, todos, orbColor);
        } else {
            drawPageTags(dc, cx, orbColor);
        }
    }

    private function drawPageHome(
        dc as Dc, cx as Number,
        score as Number, bb as Number, stress as Number,
        recState as String, recSec as Number, focus as String, orbColor as Number
    ) as Void {
        var ringCy = 90;
        var ringR = 38;
        var ringColor = recState.equals("quick_memo") ? Graphics.COLOR_RED : orbColor;

        // 背景轨道环 + 外圈细描边
        dc.setPenWidth(6);
        dc.setColor(Graphics.COLOR_DK_GRAY, Graphics.COLOR_TRANSPARENT);
        dc.drawCircle(cx, ringCy, ringR);

        // 彩色进度弧
        dc.setColor(ringColor, Graphics.COLOR_TRANSPARENT);
        var sweepDeg = ((score * 360) / 100).toNumber();
        if (sweepDeg >= 360) {
            dc.drawCircle(cx, ringCy, ringR);
        } else if (sweepDeg > 0) {
            var endDeg = 90 - sweepDeg;
            dc.drawArc(cx, ringCy, ringR, Graphics.ARC_CLOCKWISE, 90, endDeg);
        }
        dc.setPenWidth(1);

        // 环内居中文字: 确保数值和等级标签绝不重叠
        if (recState.equals("quick_memo")) {
            dc.setColor(Graphics.COLOR_RED, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, ringCy - 24, Graphics.FONT_XTINY, "速记中", Graphics.TEXT_JUSTIFY_CENTER);
            dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, ringCy - 3, Graphics.FONT_MEDIUM, formatSec(recSec), Graphics.TEXT_JUSTIFY_CENTER);
        } else {
            dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, ringCy - 23, Graphics.FONT_NUMBER_MEDIUM, score.toString(), Graphics.TEXT_JUSTIFY_CENTER);
            dc.setColor(orbColor, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, ringCy + 13, Graphics.FONT_XTINY, MindOrbStore.getLevelLabel(score), Graphics.TEXT_JUSTIFY_CENTER);
        }

        // 生理基准条 (y = 138, 圆形弦宽最充裕区域)
        var bbStr = (bb >= 0) ? bb.toString() : "--";
        var stStr = (stress >= 0) ? stress.toString() : "--";
        dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 138, Graphics.FONT_XTINY, "电 " + bbStr + "  |  压 " + stStr, Graphics.TEXT_JUSTIFY_CENTER);

        // AI 焦点摘要 (y = 159)
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 159, Graphics.FONT_XTINY, truncateStr(focus, 10), Graphics.TEXT_JUSTIFY_CENTER);

        // 底部安全区操作提示 (y = 185, 简短不裁切)
        var actionHint = recState.equals("quick_memo") ? "■ 停止速记" : "▶ 60s速记";
        dc.setColor(ringColor, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 185, Graphics.FONT_XTINY, actionHint, Graphics.TEXT_JUSTIFY_CENTER);
    }

    private function drawPageMeeting(
        dc as Dc, cx as Number,
        recState as String, recSec as Number, bookmarks as Number
    ) as Void {
        var isMeeting = recState.equals("meeting");
        var accent = isMeeting ? Graphics.COLOR_ORANGE : Graphics.COLOR_BLUE;

        dc.setColor(accent, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 44, Graphics.FONT_SMALL, "会议长录音", Graphics.TEXT_JUSTIFY_CENTER);

        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 82, Graphics.FONT_NUMBER_MEDIUM, formatSec(isMeeting ? recSec : 0), Graphics.TEXT_JUSTIFY_CENTER);

        dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
        var sub = isMeeting ? ("重点标记: " + bookmarks.toString() + " 次") : "转写后即删原音";
        dc.drawText(cx, 136, Graphics.FONT_XTINY, sub, Graphics.TEXT_JUSTIFY_CENTER);

        dc.setColor(accent, Graphics.COLOR_TRANSPARENT);
        var hint = isMeeting ? "▶ 标记 / 结束" : "▶ 开始会议";
        dc.drawText(cx, 185, Graphics.FONT_XTINY, hint, Graphics.TEXT_JUSTIFY_CENTER);
    }

    private function drawPageCommitments(
        dc as Dc, cx as Number,
        todos as Array<Object>, orbColor as Number
    ) as Void {
        dc.setColor(Graphics.COLOR_BLUE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 44, Graphics.FONT_SMALL, "AI 待办承诺", Graphics.TEXT_JUSTIFY_CENTER);

        var total = todos.size();
        if (total == 0) {
            dc.setColor(Graphics.COLOR_GREEN, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, 96, Graphics.FONT_SMALL, "今日已清空", Graphics.TEXT_JUSTIFY_CENTER);
            dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
            dc.drawText(cx, 132, Graphics.FONT_XTINY, "手机查看每日复盘", Graphics.TEXT_JUSTIFY_CENTER);
            return;
        }

        if (selectedTodoIdx >= total) {
            selectedTodoIdx = 0;
        }

        var maxShow = (total > 3) ? 3 : total;
        var y = 76;
        for (var i = 0; i < maxShow; i++) {
            var item = todos[i];
            var title = "待办 #" + (i + 1).toString();
            if (item instanceof Dictionary && item.hasKey("title")) {
                title = item["title"] as String;
            }
            var selected = (i == selectedTodoIdx);
            var prefix = selected ? "▸ " : "  ";
            var color = selected ? Graphics.COLOR_WHITE : Graphics.COLOR_LT_GRAY;
            dc.setColor(color, Graphics.COLOR_TRANSPARENT);
            dc.drawText(30, y, Graphics.FONT_XTINY, prefix + truncateStr(title, 9), Graphics.TEXT_JUSTIFY_LEFT);
            y += 28;
        }

        dc.setColor(orbColor, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 185, Graphics.FONT_XTINY, "▶ 勾选完成", Graphics.TEXT_JUSTIFY_CENTER);
    }

    private function drawPageTags(
        dc as Dc, cx as Number, orbColor as Number
    ) as Void {
        dc.setColor(Graphics.COLOR_YELLOW, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 44, Graphics.FONT_SMALL, "状态打标", Graphics.TEXT_JUSTIFY_CENTER);

        var y = 76;
        for (var i = 0; i < 4; i++) {
            var selected = (i == selectedTagIdx);
            var prefix = selected ? "● " : "○ ";
            dc.setColor(selected ? Graphics.COLOR_WHITE : Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
            dc.drawText(54, y, Graphics.FONT_XTINY, prefix + TAG_LABELS[i], Graphics.TEXT_JUSTIFY_LEFT);
            y += 24;
        }

        dc.setColor(orbColor, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, 185, Graphics.FONT_XTINY, "▶ 记录此刻", Graphics.TEXT_JUSTIFY_CENTER);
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

    private function formatSec(totalSec as Number) as String {
        var m = (totalSec / 60).toNumber();
        var s = (totalSec % 60).toNumber();
        var mStr = (m < 10) ? ("0" + m.toString()) : m.toString();
        var sStr = (s < 10) ? ("0" + s.toString()) : s.toString();
        return mStr + ":" + sStr;
    }

    private function truncateStr(s as String, maxChars as Number) as String {
        if (s.length() <= maxChars) {
            return s;
        }
        return s.substring(0, maxChars) + "…";
    }
}
