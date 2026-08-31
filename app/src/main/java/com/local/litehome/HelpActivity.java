package com.local.litehome;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** A read-only reference screen explaining how to use Lite Home's remote-control gestures. */
public final class HelpActivity extends Activity {
    private static final String[][] TOPICS = {
            {"桌面快捷方式（下方 5 个位置）",
                    "方向键选中后按确认键打开应用；长按确认键或按菜单键弹出编辑菜单，"
                            + "可替换为其他应用，或向左/向右移动调整顺序。"},
            {"全部应用（上滑进入的图标网格）",
                    "确认键直接打开选中的应用；长按确认键或按菜单键弹出菜单，"
                            + "可打开、向左/向右移动调整该应用在列表中的位置、查看应用信息或卸载。"
                            + "移动后的顺序会保存，新安装的应用会自动排在末尾，卸载的应用会自动从顺序中移除。"},
            {"数字键快捷启动",
                    "在设置的“数字键快捷启动”里，为遥控器数字键 0-9 绑定常用应用；"
                            + "回到桌面后直接按对应数字键即可秒开该应用，未绑定的数字键不受影响。"},
            {"天气城市",
                    "默认使用 IP 自动定位；也可以在设置里手动选择常见城市，或搜索输入其他城市、区县名称。"},
            {"壁纸库",
                    "在设置里选择首页背景壁纸，确认键立即应用。"
                            + "也可以在“远程配置”里从手机上传一张自定义图片作为壁纸。"},
            {"远程配置（WebUI）",
                    "在设置打开“远程配置”后，同一 WiFi 下的手机浏览器访问屏幕上的地址并输入 PIN，"
                            + "即可编辑数字键绑定、五个快捷方式、天气城市和壁纸（含上传自定义图片）。"
                            + "离开该页面会立刻关闭服务。"},
            {"自启动应用 / 开机与唤醒启动",
                    "在“自启动应用”中选择开机或唤醒屏幕后自动打开的应用；"
                            + "在“开机/唤醒启动”开关中可以随时整体关闭这个行为，只保留桌面。"},
            {"图标放大比例 / 焦点动画时长",
                    "在设置里用左右方向键调整：图标获得焦点时放大的比例，以及焦点切换动画的时长（可设为关闭）。"},
            {"待机屏保",
                    "在设置的“待机屏保”里选择空闲时长（默认关闭）。回到桌面后一段时间没有按键，"
                            + "会全屏显示大时钟和壁纸幻灯片；按任意键退出。"},
            {"系统快捷设置",
                    "桌面右上角与“设置”同一行有 Wi-Fi、蓝牙、显示三个入口，确认键直接跳转到对应的系统页面；"
                            + "设置里的“系统快捷设置”也可以打开同样的入口。"},
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new HelpView());
    }

    @Override public void onBackPressed() {
        finish();
    }

    final class HelpView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF card = new RectF();
        private final List<List<String>> wrappedBodies = new ArrayList<>();
        private float scrollOffset;
        private float contentHeight;
        private int lastWidth = -1;

        HelpView() {
            super(HelpActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setContentDescription("帮助说明，上下键滚动，返回键关闭");
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            float unit = TvTheme.unit(width, height);
            TvTheme.drawPageBackground(canvas);
            paint.setColor(TvTheme.TEXT_PRIMARY);
            paint.setTextSize(TvTheme.TITLE_SIZE * unit);
            canvas.drawText("帮助说明", width * .08f, height * .09f, paint);
            paint.setColor(TvTheme.TEXT_SECONDARY);
            paint.setTextSize(TvTheme.BODY_SIZE * unit);
            canvas.drawText("了解桌面的主要操作方式；上下键滚动，返回键关闭",
                    width * .08f, height * .135f, paint);

            float left = width * .08f, right = width * .92f;
            float bodyWidth = right - left - width * .055f * 2f;
            if (width != lastWidth) {
                lastWidth = width;
                wrappedBodies.clear();
                paint.setTextSize(TvTheme.BODY_SIZE * unit);
                for (String[] topic : TOPICS) wrappedBodies.add(wrap(topic[1], bodyWidth));
            }

            float top = height * .18f;
            float clipTop = top, clipBottom = height * .97f;
            int save = canvas.save();
            canvas.clipRect(0, clipTop, width, clipBottom);
            float y = top - scrollOffset;
            float titleGap = height * .050f, lineGap = height * .036f, cardGap = height * .022f;
            float cardPaddingTop = height * .028f, cardPaddingBottom = height * .030f;
            for (int i = 0; i < TOPICS.length; i++) {
                List<String> lines = wrappedBodies.get(i);
                float cardHeight = cardPaddingTop + titleGap + lines.size() * lineGap + cardPaddingBottom;
                card.set(left, y, right, y + cardHeight);
                if (card.bottom >= clipTop && card.top <= clipBottom) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(TvTheme.SURFACE);
                    canvas.drawRoundRect(card, TvTheme.CORNER_RADIUS * unit, TvTheme.CORNER_RADIUS * unit, paint);
                    paint.setColor(TvTheme.TEXT_PRIMARY);
                    paint.setTextSize(TvTheme.CARD_TITLE_SIZE * unit);
                    canvas.drawText(TOPICS[i][0], left + width * .028f,
                            card.top + cardPaddingTop + titleGap * .55f, paint);
                    paint.setColor(TvTheme.TEXT_SECONDARY);
                    paint.setTextSize(TvTheme.BODY_SIZE * unit);
                    float lineY = card.top + cardPaddingTop + titleGap;
                    for (String line : lines) {
                        lineY += lineGap;
                        canvas.drawText(line, left + width * .028f, lineY, paint);
                    }
                }
                y += cardHeight + cardGap;
            }
            contentHeight = y - top + scrollOffset - cardGap;
            canvas.restoreToCount(save);

            if (contentHeight > clipBottom - clipTop) {
                paint.setColor(0xffdddddd);
                paint.setTextSize(18 * unit);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(scrollOffset <= 0f ? "▼ 下滑查看更多"
                        : (scrollOffset >= maxScroll(clipBottom - clipTop) ? "已到底部" : "▲▼ 滚动"),
                        width * .92f, height * .995f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
        }

        private float maxScroll(float visibleHeight) {
            return Math.max(0f, contentHeight - visibleHeight);
        }

        private List<String> wrap(String text, float maxWidth) {
            List<String> lines = new ArrayList<>();
            int start = 0;
            while (start < text.length()) {
                int end = start + 1;
                while (end <= text.length() && paint.measureText(text, start, end) <= maxWidth) end++;
                end--;
                if (end <= start) end = start + 1;
                lines.add(text.substring(start, Math.min(end, text.length())));
                start = end;
            }
            if (lines.isEmpty()) lines.add("");
            return lines;
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                finish();
                return true;
            }
            float visibleHeight = getHeight() * .97f - getHeight() * .18f;
            float step = getHeight() * .12f;
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                scrollOffset = Math.min(maxScroll(visibleHeight), scrollOffset + step);
                invalidate();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                scrollOffset = Math.max(0f, scrollOffset - step);
                invalidate();
                return true;
            }
            return true;
        }

        @Override public boolean onGenericMotionEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
                float vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
                if (vertical != 0f) {
                    float visibleHeight = getHeight() * .97f - getHeight() * .18f;
                    float step = getHeight() * .08f;
                    scrollOffset = Math.max(0f, Math.min(maxScroll(visibleHeight),
                            scrollOffset - vertical * step));
                    invalidate();
                    return true;
                }
            }
            return super.onGenericMotionEvent(event);
        }
    }
}
