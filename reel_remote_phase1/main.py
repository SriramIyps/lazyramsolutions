import math
import sys
import webbrowser
from PySide6.QtCore import (
    QEasingCurve,
    QPoint,
    QPointF,
    QPropertyAnimation,
    QRectF,
    Qt,
    QTimer,
    QVariantAnimation,
)
from PySide6.QtGui import (
    QAction,
    QColor,
    QFont,
    QIcon,
    QKeySequence,
    QLinearGradient,
    QPainter,
    QPainterPath,
    QPen,
    QPixmap,
    QRadialGradient,
    QShortcut,
)
from PySide6.QtWidgets import (
    QApplication,
    QFrame,
    QHBoxLayout,
    QLabel,
    QMenu,
    QPushButton,
    QSizePolicy,
    QSystemTrayIcon,
    QVBoxLayout,
    QWidget,
)

from desktop_settings import ConnectionSettingsDialog, DesktopPreferences, DesktopSettingsStore
from protocol import ConnectionState
from ws_server import ReelWebSocketServer


def _lerp_color(c1: QColor, c2: QColor, t: float) -> QColor:
    """Linearly interpolate between two QColors."""
    t = max(0.0, min(1.0, t))
    return QColor(
        round(c1.red() + (c2.red() - c1.red()) * t),
        round(c1.green() + (c2.green() - c1.green()) * t),
        round(c1.blue() + (c2.blue() - c1.blue()) * t),
        round(c1.alpha() + (c2.alpha() - c1.alpha()) * t),
    )


class SpiderStage(QWidget):
    """Animated hanging spider mascot and elastic web strand above the dock."""

    def __init__(self, parent=None):
        super().__init__(parent)
        self.setFixedHeight(46)
        self.setAttribute(Qt.WidgetAttribute.WA_TransparentForMouseEvents, False)

        self._phase = 0.0
        self._sway_offset = 0.0
        self._sway_velocity = 0.0
        self._pulse = 0.0

        self._timer = QTimer(self)
        self._timer.setInterval(16)
        self._timer.timeout.connect(self._tick)
        self._timer.start()

    def nudge(self, dx: float):
        """Apply horizontal inertia when the user drags the floating dock."""
        self._sway_velocity = max(-14.0, min(14.0, self._sway_velocity - dx * 0.32))

    def trigger_pulse(self):
        """Trigger a subtle cyan energy pulse along the web thread."""
        self._pulse = 1.0

    def _tick(self):
        self._phase += 0.055
        if self._phase > math.tau * 200:
            self._phase -= math.tau * 200

        # Damped spring return for drag-induced pendulum sway.
        spring_force = -0.14 * self._sway_offset
        self._sway_velocity = (self._sway_velocity + spring_force) * 0.86
        self._sway_offset = max(-14.0, min(14.0, self._sway_offset + self._sway_velocity * 0.28))

        if self._pulse > 0.0:
            self._pulse = max(0.0, self._pulse - 0.045)

        self.update()

    def paintEvent(self, event):
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)

        anchor_x = self.width() / 2.0
        anchor_y = 1.0

        # Smooth multi-frequency bobbing + gentle pendulum sway (no loop snap).
        bob_y = math.sin(self._phase) * 2.6
        idle_sway = math.sin(self._phase * 0.67) * 2.0
        spider_x = anchor_x + idle_sway + self._sway_offset
        spider_y = 26.5 + bob_y
        tilt_deg = -(idle_sway + self._sway_offset) * 1.4

        # Subtle vertical drop-glow behind the mascot.
        aura = QRadialGradient(QPointF(spider_x, spider_y), 20.0)
        aura.setColorAt(0.0, QColor(110, 215, 255, int(36 + self._pulse * 55)))
        aura.setColorAt(1.0, QColor(110, 215, 255, 0))
        painter.fillRect(self.rect(), aura)

        # Elastic glowing silk strand from top anchor to the web knot.
        knot_x = anchor_x + (spider_x - anchor_x) * 0.82
        knot_y = spider_y - 8.5

        silk_path = QPainterPath()
        silk_path.moveTo(anchor_x, anchor_y)
        silk_path.quadTo(
            QPointF(anchor_x + (knot_x - anchor_x) * 0.35, (anchor_y + knot_y) * 0.5),
            QPointF(knot_x, knot_y),
        )

        silk_glow = QPen(QColor(135, 218, 255, int(55 + self._pulse * 110)), 3.2)
        silk_glow.setCapStyle(Qt.PenCapStyle.RoundCap)
        painter.setPen(silk_glow)
        painter.drawPath(silk_path)

        silk_grad = QLinearGradient(anchor_x, anchor_y, knot_x, knot_y)
        silk_grad.setColorAt(0.0, QColor(180, 215, 255, 95))
        silk_grad.setColorAt(0.65, QColor(175, 232, 255, int(195 + self._pulse * 60)))
        silk_grad.setColorAt(1.0, QColor(225, 248, 255, 235))
        painter.setPen(QPen(silk_grad, 1.35, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
        painter.drawPath(silk_path)

        # Traveling pulse node on click feedback.
        if self._pulse > 0.02:
            t_node = 1.0 - self._pulse
            nx = anchor_x + (knot_x - anchor_x) * (1.0 - t_node)
            ny = anchor_y + (knot_y - anchor_y) * (1.0 - t_node)
            painter.setPen(Qt.PenStyle.NoPen)
            painter.setBrush(QColor(150, 235, 255, int(210 * self._pulse)))
            painter.drawEllipse(QPointF(nx, ny), 2.4, 2.4)

        # Web knot 4-point star sparkle.
        knot_scale = 3.2 + math.sin(self._phase * 1.4) * 0.45 + self._pulse * 1.4
        star = QPainterPath()
        star.moveTo(knot_x, knot_y - knot_scale)
        star.quadTo(knot_x, knot_y, knot_x + knot_scale, knot_y)
        star.quadTo(knot_x, knot_y, knot_x, knot_y + knot_scale)
        star.quadTo(knot_x, knot_y, knot_x - knot_scale, knot_y)
        star.quadTo(knot_x, knot_y, knot_x, knot_y - knot_scale)
        painter.setPen(Qt.PenStyle.NoPen)
        painter.setBrush(QColor(175, 238, 255, 235))
        painter.drawPath(star)

        # Stylized futuristic Phase-1 spider silhouette (procedural placeholder).
        painter.save()
        painter.translate(spider_x, spider_y)
        painter.rotate(tilt_deg)

        leg_flex = math.sin(self._phase) * 1.3
        leg_outline = QPen(QColor(16, 24, 42, 165), 2.7, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap)
        leg_outline.setJoinStyle(Qt.PenJoinStyle.RoundJoin)
        leg_pen = QPen(QColor(178, 216, 255, 230), 1.4, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap)
        leg_pen.setJoinStyle(Qt.PenJoinStyle.RoundJoin)
        painter.setBrush(Qt.BrushStyle.NoBrush)

        leg_specs = [
            (-4.0, -3.5, -9.5, -7.5 - leg_flex * 0.5, -13.0, -4.0 - leg_flex),
            (-4.8, -1.0, -11.0, -2.8 - leg_flex * 0.3, -14.2, 1.8 - leg_flex * 0.7),
            (-4.6, 1.5, -10.5, 2.2 + leg_flex * 0.3, -13.0, 6.8 + leg_flex * 0.5),
            (-3.4, 3.6, -7.8, 6.8 + leg_flex * 0.4, -9.8, 10.8 + leg_flex * 0.8),
        ]
        leg_paths = []
        for x0, y0, kx, ky, ex, ey in leg_specs:
            for sign in (-1, 1):
                path = QPainterPath()
                path.moveTo(x0 * sign, y0)
                path.lineTo(kx * sign, ky)
                path.lineTo(ex * sign, ey)
                leg_paths.append(path)

        painter.setPen(leg_outline)
        for path in leg_paths:
            painter.drawPath(path)
        painter.setPen(leg_pen)
        for path in leg_paths:
            painter.drawPath(path)

        # Abdomen + cephalothorax body with dark metallic gradient.
        body_grad = QLinearGradient(0, -8, 0, 9)
        body_grad.setColorAt(0.0, QColor(72, 88, 134))
        body_grad.setColorAt(0.55, QColor(34, 42, 70))
        body_grad.setColorAt(1.0, QColor(18, 24, 42))
        painter.setPen(QPen(QColor(145, 208, 255, 165), 1.0))
        painter.setBrush(body_grad)
        painter.drawEllipse(QRectF(-5.2, -7.2, 10.4, 9.6))
        painter.drawEllipse(QRectF(-3.8, 0.8, 7.6, 6.6))

        # Subtle cyber-emblem chevron on abdomen.
        painter.setPen(QPen(QColor(115, 224, 255, 165), 1.0, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
        painter.drawLine(QPointF(-2.0, -3.4), QPointF(0.0, -1.5))
        painter.drawLine(QPointF(0.0, -1.5), QPointF(2.0, -3.4))

        # Glowing cyan eyes facing downward.
        painter.setPen(Qt.PenStyle.NoPen)
        painter.setBrush(QColor(130, 236, 255, 245))
        painter.drawEllipse(QPointF(-1.7, 5.2), 1.15, 1.35)
        painter.drawEllipse(QPointF(1.7, 5.2), 1.15, 1.35)

        painter.restore()


class GlassDock(QFrame):
    """Dark translucent glass dock with unclipped multi-layer soft shadow."""

    def __init__(self, parent=None):
        super().__init__(parent)
        self.setObjectName("dock")
        self.setFixedSize(244, 136)
        self.setStyleSheet("QFrame#dock { background: transparent; border: 0; }")

    def paintEvent(self, event):
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)

        rect = QRectF(0.5, 0.5, self.width() - 1.0, self.height() - 1.0)
        radius = 17.5

        # Frosted dark-glass body gradient.
        glass_grad = QLinearGradient(0, 0, 0, self.height())
        glass_grad.setColorAt(0.0, QColor(20, 27, 42, 242))
        glass_grad.setColorAt(0.5, QColor(14, 19, 31, 244))
        glass_grad.setColorAt(1.0, QColor(10, 14, 24, 248))

        painter.setPen(Qt.PenStyle.NoPen)
        painter.setBrush(glass_grad)
        painter.drawRoundedRect(rect, radius, radius)

        # Ambient futuristic cyan glow under the web attachment point.
        top_glow = QRadialGradient(QPointF(self.width() * 0.5, 0.0), 96.0)
        top_glow.setColorAt(0.0, QColor(95, 200, 255, 34))
        top_glow.setColorAt(1.0, QColor(95, 200, 255, 0))
        painter.save()
        clip = QPainterPath()
        clip.addRoundedRect(rect, radius, radius)
        painter.setClipPath(clip)
        painter.fillRect(rect, top_glow)

        # Subtle warm violet-magenta ambient bloom near the Instagram icon.
        ig_glow = QRadialGradient(QPointF(24.0, 20.0), 48.0)
        ig_glow.setColorAt(0.0, QColor(240, 82, 130, 26))
        ig_glow.setColorAt(1.0, QColor(240, 82, 130, 0))
        painter.fillRect(rect, ig_glow)

        # Inner specular rim highlight along the top edge.
        inner_rect = rect.adjusted(1.0, 1.0, -1.0, -1.0)
        inner_pen = QPen(QColor(255, 255, 255, 20), 1.0)
        painter.setPen(inner_pen)
        painter.setBrush(Qt.BrushStyle.NoBrush)
        painter.drawRoundedRect(inner_rect, radius - 1.0, radius - 1.0)
        painter.restore()

        # Outer glass edge gradient border.
        border_grad = QLinearGradient(0, 0, 0, self.height())
        border_grad.setColorAt(0.0, QColor(158, 210, 255, 135))
        border_grad.setColorAt(0.5, QColor(108, 152, 205, 72))
        border_grad.setColorAt(1.0, QColor(78, 110, 156, 52))
        painter.setPen(QPen(border_grad, 1.05))
        painter.setBrush(Qt.BrushStyle.NoBrush)
        painter.drawRoundedRect(rect, radius, radius)

        # Micro HUD corner accents aligned inside the straight top edge.
        hud_pen = QPen(QColor(115, 214, 255, 95), 1.15, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap)
        painter.setPen(hud_pen)
        painter.drawLine(QPointF(20, 1.4), QPointF(32, 1.4))
        painter.drawLine(QPointF(self.width() - 32, 1.4), QPointF(self.width() - 20, 1.4))


class AnimatedControlButton(QPushButton):
    """Primary glass control key with animated hover glow and crisp vector glyph."""

    def __init__(self, icon_kind: str, tooltip: str, parent=None):
        super().__init__(parent)
        self._icon_kind = icon_kind
        self._hover = 0.0
        self._press = 0.0

        self.setFixedSize(70, 30)
        self.setToolTip(tooltip)
        self.setCursor(Qt.CursorShape.PointingHandCursor)

        self._hover_anim = QVariantAnimation(self)
        self._hover_anim.setDuration(150)
        self._hover_anim.setEasingCurve(QEasingCurve.Type.OutCubic)
        self._hover_anim.valueChanged.connect(self._set_hover)

        self._press_anim = QVariantAnimation(self)
        self._press_anim.setDuration(95)
        self._press_anim.setEasingCurve(QEasingCurve.Type.OutCubic)
        self._press_anim.valueChanged.connect(self._set_press)

    def set_active(self, active: bool):
        if self._active != active:
            self._active = active
            self.update()

    def _set_hover(self, value):
        self._hover = float(value)
        self.update()

    def _set_press(self, value):
        self._press = float(value)
        self.update()

    def enterEvent(self, event):
        self._hover_anim.stop()
        self._hover_anim.setStartValue(self._hover)
        self._hover_anim.setEndValue(1.0)
        self._hover_anim.start()
        super().enterEvent(event)

    def leaveEvent(self, event):
        self._hover_anim.stop()
        self._hover_anim.setStartValue(self._hover)
        self._hover_anim.setEndValue(0.0)
        self._hover_anim.start()
        super().leaveEvent(event)

    def mousePressEvent(self, event):
        if event.button() == Qt.MouseButton.LeftButton:
            self._press_anim.stop()
            self._press_anim.setStartValue(self._press)
            self._press_anim.setEndValue(1.0)
            self._press_anim.start()
        super().mousePressEvent(event)

    def mouseReleaseEvent(self, event):
        self._press_anim.stop()
        self._press_anim.setStartValue(self._press)
        self._press_anim.setEndValue(0.0)
        self._press_anim.start()
        super().mouseReleaseEvent(event)

    def paintEvent(self, event):
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)

        inset = 0.6 + self._press * 0.8
        rect = QRectF(inset, inset, self.width() - inset * 2, self.height() - inset * 2)
        radius = 8.5

        top_idle = QColor(44, 57, 80, 210)
        top_hover = QColor(68, 96, 134, 240)
        top_press = QColor(34, 108, 152, 235)
        bot_idle = QColor(31, 41, 60, 218)
        bot_hover = QColor(45, 66, 96, 242)
        bot_press = QColor(24, 78, 114, 240)

        c_top = _lerp_color(_lerp_color(top_idle, top_hover, self._hover), top_press, self._press)
        c_bot = _lerp_color(_lerp_color(bot_idle, bot_hover, self._hover), bot_press, self._press)

        bg = QLinearGradient(0, rect.top(), 0, rect.bottom())
        bg.setColorAt(0.0, c_top)
        bg.setColorAt(1.0, c_bot)
        painter.setPen(Qt.PenStyle.NoPen)
        painter.setBrush(bg)
        painter.drawRoundedRect(rect, radius, radius)

        # Subtle top glass reflection inside button.
        painter.setPen(QPen(QColor(255, 255, 255, int(22 + self._hover * 20)), 1.0))
        painter.setBrush(Qt.BrushStyle.NoBrush)
        painter.drawLine(
            QPointF(rect.left() + 8, rect.top() + 1.0),
            QPointF(rect.right() - 8, rect.top() + 1.0),
        )

        # Animated cyan border glow.
        border_color = _lerp_color(
            QColor(145, 182, 224, 62),
            QColor(115, 216, 255, 205),
            max(self._hover, self._press),
        )
        painter.setPen(QPen(border_color, 1.05))
        painter.drawRoundedRect(rect, radius, radius)

        # Crisp geometric vector icon.
        cx = self.width() / 2.0
        cy = self.height() / 2.0 + self._press * 0.5
        glyph_color = _lerp_color(QColor(226, 238, 255), QColor(255, 255, 255), self._hover)
        glyph_pen = QPen(glyph_color, 2.2, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap)
        glyph_pen.setJoinStyle(Qt.PenJoinStyle.RoundJoin)
        painter.setPen(glyph_pen)
        painter.setBrush(Qt.BrushStyle.NoBrush)

        if self._icon_kind == "prev":
            path = QPainterPath()
            path.moveTo(cx + 3.0, cy - 4.8)
            path.lineTo(cx - 2.6, cy)
            path.lineTo(cx + 3.0, cy + 4.8)
            painter.drawPath(path)
        elif self._icon_kind == "next":
            path = QPainterPath()
            path.moveTo(cx - 3.0, cy - 4.8)
            path.lineTo(cx + 2.6, cy)
            path.lineTo(cx - 3.0, cy + 4.8)
            painter.drawPath(path)
        elif self._icon_kind == "pause":
            painter.setPen(Qt.PenStyle.NoPen)
            painter.setBrush(glyph_color)
            painter.drawRoundedRect(QRectF(cx - 4.5, cy - 5.2, 3.0, 10.4), 1.3, 1.3)
            painter.drawRoundedRect(QRectF(cx + 1.5, cy - 5.2, 3.0, 10.4), 1.3, 1.3)


class MiniActionButton(QPushButton):
    """Compact footer action pill with matching monochrome vector icon and hover fade."""

    def __init__(self, icon_kind: str, label: str, tooltip: str = "", parent=None):
        super().__init__(parent)
        self._icon_kind = icon_kind
        self._label = label
        self._hover = 0.0
        self._press = 0.0
        self._active = False

        if tooltip:
            self.setToolTip(tooltip)
        self.setFixedHeight(20)
        self.setSizePolicy(QSizePolicy.Policy.Expanding, QSizePolicy.Policy.Fixed)
        self.setCursor(Qt.CursorShape.PointingHandCursor)

        self._hover_anim = QVariantAnimation(self)
        self._hover_anim.setDuration(140)
        self._hover_anim.setEasingCurve(QEasingCurve.Type.OutCubic)
        self._hover_anim.valueChanged.connect(self._set_hover)

    def set_active(self, active: bool):
        if self._active != active:
            self._active = active
            self.update()

    def _set_hover(self, value):
        self._hover = float(value)
        self.update()

    def enterEvent(self, event):
        self._hover_anim.stop()
        self._hover_anim.setStartValue(self._hover)
        self._hover_anim.setEndValue(1.0)
        self._hover_anim.start()
        super().enterEvent(event)

    def leaveEvent(self, event):
        self._hover_anim.stop()
        self._hover_anim.setStartValue(self._hover)
        self._hover_anim.setEndValue(0.0)
        self._hover_anim.start()
        super().leaveEvent(event)

    def mousePressEvent(self, event):
        if event.button() == Qt.MouseButton.LeftButton:
            self._press = 1.0
            self.update()
        super().mousePressEvent(event)

    def mouseReleaseEvent(self, event):
        self._press = 0.0
        self.update()
        super().mouseReleaseEvent(event)

    def paintEvent(self, event):
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)

        rect = QRectF(0.5, 0.5, self.width() - 1.0, self.height() - 1.0)
        pill_alpha = int(self._hover * 68 + self._press * 45 + (75 if self._active else 0))
        if pill_alpha > 0:
            border_alpha = max(int(self._hover * 95), 160 if self._active else 0)
            painter.setPen(QPen(QColor(120, 210, 255, border_alpha), 0.9))
            painter.setBrush(QColor(46, 118, 168, min(220, pill_alpha)))
            painter.drawRoundedRect(rect, 6.0, 6.0)

        emphasis = max(self._hover, self._press, 0.85 if self._active else 0.0)
        fg = _lerp_color(QColor(168, 198, 226), QColor(255, 255, 255), emphasis)
        accent = _lerp_color(fg, QColor(126, 224, 255), max(self._hover * 0.7, 0.9 if self._active else 0.0))

        font = QFont("Segoe UI", 7)
        font.setWeight(QFont.Weight.Bold)
        font.setLetterSpacing(QFont.SpacingType.AbsoluteSpacing, 0.5)
        painter.setFont(font)

        fm = painter.fontMetrics()
        text_w = fm.horizontalAdvance(self._label)
        icon_w = 10.0
        gap = 3.5
        total_w = icon_w + gap + text_w
        start_x = (self.width() - total_w) / 2.0
        cy = self.height() / 2.0 + self._press * 0.4

        # Monochrome vector icon aligned with text.
        ix = start_x + icon_w / 2.0
        painter.setPen(QPen(accent, 1.25, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap, Qt.PenJoinStyle.RoundJoin))
        painter.setBrush(Qt.BrushStyle.NoBrush)

        if self._icon_kind == "like":
            heart = QPainterPath()
            heart.moveTo(ix, cy + 3.4)
            heart.cubicTo(ix - 4.8, cy + 0.4, ix - 4.4, cy - 3.8, ix - 1.6, cy - 3.2)
            heart.cubicTo(ix - 0.5, cy - 2.9, ix, cy - 1.7, ix, cy - 1.7)
            heart.cubicTo(ix, cy - 1.7, ix + 0.5, cy - 2.9, ix + 1.6, cy - 3.2)
            heart.cubicTo(ix + 4.4, cy - 3.8, ix + 4.8, cy + 0.4, ix, cy + 3.4)
            painter.drawPath(heart)
        elif self._icon_kind == "comments":
            bubble = QPainterPath()
            bubble.addRoundedRect(QRectF(ix - 4.0, cy - 3.6, 8.0, 5.8), 2.0, 2.0)
            painter.drawPath(bubble)
            tail = QPainterPath()
            tail.moveTo(ix - 1.5, cy + 2.2)
            tail.lineTo(ix - 3.2, cy + 4.1)
            tail.lineTo(ix + 0.6, cy + 2.2)
            painter.drawPath(tail)
        elif self._icon_kind == "speed":
            bolt = QPainterPath()
            bolt.moveTo(ix + 1.1, cy - 4.1)
            bolt.lineTo(ix - 2.4, cy + 0.3)
            bolt.lineTo(ix + 0.2, cy + 0.3)
            bolt.lineTo(ix - 1.1, cy + 4.1)
            bolt.lineTo(ix + 2.6, cy - 0.5)
            bolt.lineTo(ix - 0.1, cy - 0.5)
            bolt.closeSubpath()
            painter.setBrush(accent)
            painter.setPen(Qt.PenStyle.NoPen)
            painter.drawPath(bolt)
        elif self._icon_kind == "mute":
            spk = QPainterPath()
            spk.moveTo(ix - 3.4, cy - 1.4)
            spk.lineTo(ix - 1.7, cy - 1.4)
            spk.lineTo(ix + 0.7, cy - 3.4)
            spk.lineTo(ix + 0.7, cy + 3.4)
            spk.lineTo(ix - 1.7, cy + 1.4)
            spk.lineTo(ix - 3.4, cy + 1.4)
            spk.closeSubpath()
            painter.drawPath(spk)
            painter.drawArc(QRectF(ix + 0.2, cy - 2.4, 3.4, 4.8), -55 * 16, 110 * 16)

        text_rect = QRectF(start_x + icon_w + gap, self._press * 0.4, text_w + 2.0, self.height())
        painter.setPen(fg)
        painter.drawText(text_rect, Qt.AlignmentFlag.AlignVCenter | Qt.AlignmentFlag.AlignLeft, self._label)


class InstagramButton(QPushButton):
    """Crisp vector Instagram pill button with smooth hover highlight."""

    def __init__(self, parent=None):
        super().__init__(parent)
        self._hover = 0.0
        self.setObjectName("instagram")
        self.setFixedSize(25, 25)
        self.setToolTip("Open Instagram Reels")
        self.setCursor(Qt.CursorShape.PointingHandCursor)

        self._hover_anim = QVariantAnimation(self)
        self._hover_anim.setDuration(150)
        self._hover_anim.setEasingCurve(QEasingCurve.Type.OutCubic)
        self._hover_anim.valueChanged.connect(self._set_hover)

    def set_active(self, active: bool):
        if self._active != active:
            self._active = active
            self.update()

    def _set_hover(self, value):
        self._hover = float(value)
        self.update()

    def enterEvent(self, event):
        self._hover_anim.stop()
        self._hover_anim.setStartValue(self._hover)
        self._hover_anim.setEndValue(1.0)
        self._hover_anim.start()
        super().enterEvent(event)

    def leaveEvent(self, event):
        self._hover_anim.stop()
        self._hover_anim.setStartValue(self._hover)
        self._hover_anim.setEndValue(0.0)
        self._hover_anim.start()
        super().leaveEvent(event)

    def paintEvent(self, event):
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)

        rect = QRectF(0.5, 0.5, self.width() - 1.0, self.height() - 1.0)
        grad = QLinearGradient(0, self.height(), self.width(), 0)
        grad.setColorAt(0.0, QColor("#fcb045"))
        grad.setColorAt(0.45, QColor("#fd1d1d"))
        grad.setColorAt(1.0, QColor("#833ab4"))

        painter.setPen(QPen(QColor(255, 255, 255, int(45 + self._hover * 145)), 1.0))
        painter.setBrush(grad)
        painter.drawRoundedRect(rect, 7.5, 7.5)

        if self._hover > 0.01:
            painter.setPen(Qt.PenStyle.NoPen)
            painter.setBrush(QColor(255, 255, 255, int(32 * self._hover)))
            painter.drawRoundedRect(rect, 7.5, 7.5)

        # Crisp vector Instagram camera emblem.
        cx = self.width() / 2.0
        cy = self.height() / 2.0
        painter.setPen(QPen(QColor(255, 255, 255, 245), 1.45))
        painter.setBrush(Qt.BrushStyle.NoBrush)
        painter.drawRoundedRect(QRectF(cx - 6.2, cy - 6.2, 12.4, 12.4), 3.4, 3.4)
        painter.drawEllipse(QPointF(cx, cy), 2.9, 2.9)
        painter.setPen(Qt.PenStyle.NoPen)
        painter.setBrush(QColor(255, 255, 255, 245))
        painter.drawEllipse(QPointF(cx + 3.6, cy - 3.6), 0.9, 0.9)


class StatusIndicator(QWidget):
    """Breathing connection state indicator (disconnected, connecting, connected)."""

    _STATE_COLORS = {
        ConnectionState.DISCONNECTED.value: QColor(244, 193, 98),
        ConnectionState.CONNECTING.value: QColor(115, 214, 255),
        ConnectionState.CONNECTED.value: QColor(74, 222, 128),
    }

    def __init__(self, parent=None):
        super().__init__(parent)
        self.setFixedSize(14, 14)
        self._state = ConnectionState.DISCONNECTED.value
        self.setToolTip("Disconnected — waiting for phone on Wi-Fi")
        self._phase = 0.0

        self._timer = QTimer(self)
        self._timer.setInterval(33)
        self._timer.timeout.connect(self._tick)
        self._timer.start()

    def set_connection_state(self, state: str, detail: str):
        self._state = state
        self.setToolTip(detail)
        self.update()

    def _tick(self):
        self._phase = (self._phase + 0.08) % math.tau
        self.update()

    def paintEvent(self, event):
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)

        base = self._STATE_COLORS.get(self._state, QColor(244, 193, 98))
        pulse = 0.5 + 0.5 * math.sin(self._phase)
        center = QPointF(self.width() / 2.0, self.height() / 2.0)

        halo = QRadialGradient(center, 6.8)
        halo.setColorAt(0.0, QColor(base.red(), base.green(), base.blue(), int(85 + pulse * 85)))
        halo.setColorAt(1.0, QColor(base.red(), base.green(), base.blue(), 0))
        painter.setPen(Qt.PenStyle.NoPen)
        painter.setBrush(halo)
        painter.drawEllipse(center, 6.8, 6.8)

        painter.setBrush(QColor(base.red(), base.green(), base.blue(), int(205 + pulse * 50)))
        painter.drawEllipse(center, 3.0, 3.0)


class CloseButton(QPushButton):
    """Discreet close button so the frameless Tool window can be dismissed cleanly."""

    def __init__(self, parent=None):
        super().__init__(parent)
        self._hover = 0.0
        self.setFixedSize(16, 16)
        self.setToolTip("Close Reel Remote")
        self.setCursor(Qt.CursorShape.PointingHandCursor)

        self._hover_anim = QVariantAnimation(self)
        self._hover_anim.setDuration(130)
        self._hover_anim.valueChanged.connect(self._set_hover)

    def set_active(self, active: bool):
        if self._active != active:
            self._active = active
            self.update()

    def _set_hover(self, value):
        self._hover = float(value)
        self.update()

    def enterEvent(self, event):
        self._hover_anim.stop()
        self._hover_anim.setStartValue(self._hover)
        self._hover_anim.setEndValue(1.0)
        self._hover_anim.start()
        super().enterEvent(event)

    def leaveEvent(self, event):
        self._hover_anim.stop()
        self._hover_anim.setStartValue(self._hover)
        self._hover_anim.setEndValue(0.0)
        self._hover_anim.start()
        super().leaveEvent(event)

    def paintEvent(self, event):
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)

        if self._hover > 0.01:
            painter.setPen(Qt.PenStyle.NoPen)
            painter.setBrush(QColor(255, 102, 118, int(52 * self._hover)))
            painter.drawRoundedRect(QRectF(1, 1, self.width() - 2, self.height() - 2), 5, 5)

        fg = _lerp_color(QColor(112, 132, 160), QColor(255, 136, 150), self._hover)
        painter.setPen(QPen(fg, 1.35, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
        cx = self.width() / 2.0
        cy = self.height() / 2.0
        painter.drawLine(QPointF(cx - 2.6, cy - 2.6), QPointF(cx + 2.6, cy + 2.6))
        painter.drawLine(QPointF(cx + 2.6, cy - 2.6), QPointF(cx - 2.6, cy + 2.6))


def _build_tray_icon() -> QIcon:
    """Render a crisp programmatic cyber-spider icon for the system tray."""
    pix = QPixmap(32, 32)
    pix.fill(Qt.GlobalColor.transparent)
    painter = QPainter(pix)
    painter.setRenderHint(QPainter.RenderHint.Antialiasing)
    painter.setPen(QPen(QColor(115, 214, 255, 190), 1.4))
    painter.setBrush(QColor(14, 19, 31, 245))
    painter.drawRoundedRect(QRectF(2, 2, 28, 28), 8, 8)
    painter.setPen(QPen(QColor(165, 228, 255), 1.6, Qt.PenStyle.SolidLine, Qt.PenCapStyle.RoundCap))
    painter.drawLine(QPointF(16, 4), QPointF(16, 11))
    painter.setBrush(QColor(115, 214, 255))
    painter.drawEllipse(QPointF(16, 17), 5.5, 5.5)
    painter.setPen(Qt.PenStyle.NoPen)
    painter.setBrush(QColor(11, 15, 26))
    painter.drawEllipse(QPointF(14, 18), 1.2, 1.2)
    painter.drawEllipse(QPointF(18, 18), 1.2, 1.2)
    painter.end()
    return QIcon(pix)


class ReelRemote(QWidget):
    DEFAULT_TOAST = "Drag the bar to move it"

    def __init__(
        self,
        bind_host: str | None = None,
        port: int | None = None,
        enable_tray: bool = True,
    ):
        super().__init__()
        self.drag_offset = None
        self._last_drag_x = None
        self._appeared = False
        self._force_quit = False
        self._speed_2x_active = False
        self._accessibility_enabled = False
        self._in_instagram = False
        self._last_cmd_sent_ms = 0.0

        self._settings_store = DesktopSettingsStore()
        self._prefs: DesktopPreferences = self._settings_store.load()
        self._explicit_host = bind_host
        if port is not None:
            self._prefs.port = port

        self.setWindowTitle("LAZY RAM SOLUTIONS — Reel Remote")
        self.setFixedSize(260, 194)
        self.setWindowFlags(
            Qt.WindowType.FramelessWindowHint
            | Qt.WindowType.WindowStaysOnTopHint
            | Qt.WindowType.Tool
        )
        self.setAttribute(Qt.WidgetAttribute.WA_TranslucentBackground)
        self.setCursor(Qt.CursorShape.OpenHandCursor)

        self._toast_timer = QTimer(self)
        self._toast_timer.setSingleShot(True)
        self._toast_timer.timeout.connect(self._reset_toast)

        self.server = ReelWebSocketServer(self)
        self.server.state_changed.connect(self._on_server_state_changed)
        self.server.server_running_changed.connect(self._on_server_running_changed)
        self.server.endpoint_changed.connect(self._on_endpoint_or_code_changed)
        self.server.pairing_code_changed.connect(self._on_endpoint_or_code_changed)
        self.server.client_connected.connect(self._on_client_connected)
        self.server.client_disconnected.connect(self._on_client_disconnected)
        self.server.auth_failed.connect(self._on_auth_failed)
        self.server.command_ack_received.connect(self._on_command_ack)
        self.server.client_status_received.connect(self._on_client_status)

        self._build_ui()
        self._setup_shortcuts()
        self.tray: QSystemTrayIcon | None = None
        if enable_tray and QSystemTrayIcon.isSystemTrayAvailable():
            self._setup_tray()

        self._start_server_from_prefs()
        self._update_hud_strip()

    def _build_ui(self):
        root = QVBoxLayout(self)
        root.setContentsMargins(0, 2, 0, 10)
        root.setSpacing(0)

        self.stage = SpiderStage(self)
        root.addWidget(self.stage)

        self.dock = GlassDock(self)
        root.addWidget(self.dock, alignment=Qt.AlignmentFlag.AlignHCenter)

        layout = QVBoxLayout(self.dock)
        layout.setContentsMargins(11, 8, 11, 7)
        layout.setSpacing(5)

        header = QHBoxLayout()
        header.setSpacing(6)

        self.instagram = InstagramButton(self.dock)
        self.instagram.clicked.connect(
            lambda: (self.stage.trigger_pulse(), webbrowser.open("https://www.instagram.com/reels/"))
        )
        header.addWidget(self.instagram)

        title_box = QVBoxLayout()
        title_box.setContentsMargins(0, 0, 0, 0)
        title_box.setSpacing(0)

        title = QLabel("LAZY RAM SOLUTIONS")
        title.setStyleSheet(
            "color: #eff6ff; font-family: 'Segoe UI'; font-size: 8.5px; "
            "font-weight: 800; letter-spacing: 0.7px; background: transparent;"
        )
        subtitle = QLabel("REEL REMOTE  •  WI-FI LINK")
        subtitle.setStyleSheet(
            "color: #8ea5c4; font-family: 'Segoe UI'; font-size: 6.8px; "
            "font-weight: 600; letter-spacing: 0.55px; background: transparent;"
        )
        title_box.addWidget(title)
        title_box.addWidget(subtitle)
        header.addLayout(title_box)
        header.addStretch()

        self.status_dot = StatusIndicator(self.dock)
        header.addWidget(self.status_dot)

        self.close_btn = CloseButton(self.dock)
        self.close_btn.clicked.connect(self.close)
        header.addWidget(self.close_btn)
        layout.addLayout(header)

        self.hud_btn = QPushButton("Starting Wi-Fi server...", self.dock)
        self.hud_btn.setFixedHeight(17)
        self.hud_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        self.hud_btn.setToolTip("Click to copy local IP, port, and 6-digit pairing code")
        self.hud_btn.setStyleSheet("""
            QPushButton {
                color: #9ed9ff;
                background: rgba(15, 24, 40, 185);
                border: 1px solid rgba(115, 214, 255, 65);
                border-radius: 6px;
                font-family: 'Consolas', 'Segoe UI';
                font-size: 7.5px;
                font-weight: 700;
                letter-spacing: 0.4px;
                padding: 0 6px;
            }
            QPushButton:hover {
                color: #ffffff;
                background: rgba(28, 48, 76, 215);
                border: 1px solid rgba(115, 214, 255, 165);
            }
        """)
        self.hud_btn.clicked.connect(self._copy_connection_info)
        layout.addWidget(self.hud_btn)

        controls = QHBoxLayout()
        controls.setSpacing(6)
        self.prev_btn = AnimatedControlButton("prev", "Previous reel (Left / Up)", self.dock)
        self.pause_btn = AnimatedControlButton("pause", "Pause / resume (Space / K)", self.dock)
        self.next_btn = AnimatedControlButton("next", "Next reel (Right / Down)", self.dock)
        self.prev_btn.clicked.connect(lambda: self._dispatch_reel_action("prev_reel", "Previous reel"))
        self.pause_btn.clicked.connect(lambda: self._dispatch_reel_action("pause_resume", "Pause / resume"))
        self.next_btn.clicked.connect(lambda: self._dispatch_reel_action("next_reel", "Next reel"))
        controls.addWidget(self.prev_btn)
        controls.addWidget(self.pause_btn)
        controls.addWidget(self.next_btn)
        layout.addLayout(controls)

        footer = QHBoxLayout()
        footer.setContentsMargins(0, 1, 0, 0)
        footer.setSpacing(4)
        self.like_btn = MiniActionButton("like", "LIKE", "Like / unlike (L)", self.dock)
        self.comments_btn = MiniActionButton("comments", "CMTS", "Open comments (C)", self.dock)
        self.speed_btn = MiniActionButton("speed", "2×", "Toggle 2× speed hold (2 / S)", self.dock)
        self.mute_btn = MiniActionButton("mute", "MUTE", "Mute / unmute (M)", self.dock)
        self.like_btn.clicked.connect(lambda: self._dispatch_reel_action("like", "Like"))
        self.comments_btn.clicked.connect(lambda: self._dispatch_reel_action("comments", "Comments"))
        self.speed_btn.clicked.connect(self._toggle_speed_2x)
        self.mute_btn.clicked.connect(lambda: self._dispatch_reel_action("mute", "Mute"))
        footer.addWidget(self.like_btn)
        footer.addWidget(self.comments_btn)
        footer.addWidget(self.speed_btn)
        footer.addWidget(self.mute_btn)
        layout.addLayout(footer)

        self.toast = QLabel(self.DEFAULT_TOAST, self.dock)
        self.toast.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self.toast.setFixedHeight(14)
        self._set_toast_style(active=False)
        layout.addWidget(self.toast)

    def _setup_shortcuts(self):
        bindings = [
            ("Left", lambda: self._dispatch_reel_action("prev_reel", "Previous reel")),
            ("Up", lambda: self._dispatch_reel_action("prev_reel", "Previous reel")),
            ("Right", lambda: self._dispatch_reel_action("next_reel", "Next reel")),
            ("Down", lambda: self._dispatch_reel_action("next_reel", "Next reel")),
            ("Space", lambda: self._dispatch_reel_action("pause_resume", "Pause / resume")),
            ("K", lambda: self._dispatch_reel_action("pause_resume", "Pause / resume")),
            ("L", lambda: self._dispatch_reel_action("like", "Like")),
            ("C", lambda: self._dispatch_reel_action("comments", "Comments")),
            ("2", self._toggle_speed_2x),
            ("S", self._toggle_speed_2x),
            ("M", lambda: self._dispatch_reel_action("mute", "Mute")),
            ("Ctrl+Shift+C", self._copy_connection_info),
            ("Ctrl+Shift+R", self._regenerate_code_with_toast),
        ]
        self._shortcuts = []
        for seq, handler in bindings:
            sc = QShortcut(QKeySequence(seq), self)
            sc.setContext(Qt.ShortcutContext.WidgetWithChildrenShortcut)
            sc.activated.connect(handler)
            self._shortcuts.append(sc)

    def _setup_tray(self):
        tray = QSystemTrayIcon(_build_tray_icon(), self)
        tray.setToolTip("LAZY RAM SOLUTIONS — Reel Remote")
        menu = QMenu()
        self._tray_toggle_win_act = QAction("Hide Floating Bar", menu)
        self._tray_toggle_win_act.triggered.connect(self._toggle_window_visibility)
        menu.addAction(self._tray_toggle_win_act)

        self._tray_status_act = QAction("Status: Disconnected", menu)
        self._tray_status_act.setEnabled(False)
        menu.addAction(self._tray_status_act)
        menu.addSeparator()

        self._tray_server_act = QAction("Stop Server", menu)
        self._tray_server_act.triggered.connect(self._toggle_server_running)
        menu.addAction(self._tray_server_act)

        copy_act = QAction("Copy IP, Port & Code", menu)
        copy_act.triggered.connect(self._copy_connection_info)
        menu.addAction(copy_act)

        new_code_act = QAction("New Pairing Code", menu)
        new_code_act.triggered.connect(self._regenerate_code_with_toast)
        menu.addAction(new_code_act)

        settings_act = QAction("Connection Settings...", menu)
        settings_act.triggered.connect(self._open_settings_dialog)
        menu.addAction(settings_act)

        menu.addSeparator()
        quit_act = QAction("Quit", menu)
        quit_act.triggered.connect(self.quit_app)
        menu.addAction(quit_act)

        tray.setContextMenu(menu)
        tray.activated.connect(self._on_tray_activated)
        tray.show()
        self.tray = tray

    def _on_tray_activated(self, reason):
        if reason in (
            QSystemTrayIcon.ActivationReason.Trigger,
            QSystemTrayIcon.ActivationReason.DoubleClick,
        ):
            self._toggle_window_visibility()

    def _toggle_window_visibility(self):
        if self.isVisible():
            self.hide()
        else:
            self.show()
            self.raise_()
            self.activateWindow()
        self._sync_tray_labels()

    def _sync_tray_labels(self):
        if self.tray is None:
            return
        self._tray_toggle_win_act.setText(
            "Hide Floating Bar" if self.isVisible() else "Show Floating Bar"
        )
        self._tray_server_act.setText(
            "Stop Server" if self.server.is_running else "Start Server"
        )
        if self.server.state == ConnectionState.CONNECTED:
            self._tray_status_act.setText(f"Connected: {self.server.active_device_name}")
        elif self.server.is_running:
            self._tray_status_act.setText(f"Listening: {self.server.host}:{self.server.port}")
        else:
            self._tray_status_act.setText("Server Stopped")

    def _start_server_from_prefs(self):
        host = self._explicit_host
        if host is None and self._prefs.loopback_only:
            host = "127.0.0.1"
        self.server.start(host=host, port=self._prefs.port)

    def _toggle_server_running(self):
        if self.server.is_running:
            self.server.stop()
            self._show_toast("Wi-Fi server stopped", color_hex="#f2c879")
        else:
            if self._start_server_from_prefs():
                self._show_toast("Wi-Fi server started", color_hex="#8be0ff")
            else:
                self._show_toast("Failed to start server", color_hex="#ff8e9b")
        self._update_hud_strip()
        self._sync_tray_labels()

    def _regenerate_code_with_toast(self):
        self.server.regenerate_pairing_code()
        self.stage.trigger_pulse()
        self._show_toast("Generated new 6-digit code", color_hex="#8be0ff")

    def _open_settings_dialog(self):
        endpoint = f"{self.server.host}:{self.server.port}" if self.server.is_running else "Stopped"

        def on_toggle():
            self._toggle_server_running()
            ep = f"{self.server.host}:{self.server.port}" if self.server.is_running else "Stopped"
            return self.server.is_running, ep, self.server.pairing_code

        def on_new_code():
            self._regenerate_code_with_toast()
            ep = f"{self.server.host}:{self.server.port}" if self.server.is_running else "Stopped"
            return ep, self.server.pairing_code, self.server.is_running

        dlg = ConnectionSettingsDialog(
            prefs=self._prefs,
            server_running=self.server.is_running,
            endpoint_text=endpoint,
            pairing_code=self.server.pairing_code,
            on_toggle_server=on_toggle,
            on_new_code=on_new_code,
            parent=self,
        )
        if dlg.exec() == ConnectionSettingsDialog.DialogCode.Accepted:
            new_prefs = dlg.result_preferences()
            network_changed = (
                new_prefs.port != self._prefs.port
                or new_prefs.loopback_only != self._prefs.loopback_only
            )
            self._prefs = new_prefs
            self._settings_store.save(new_prefs)
            if network_changed and self.server.is_running:
                self.server.stop()
                self._start_server_from_prefs()
                self._update_hud_strip()
                self._show_toast("Updated Wi-Fi settings", color_hex="#8be0ff")

    def _dispatch_reel_action(self, action: str, label: str):
        import time as _time

        now = _time.monotonic() * 1000.0
        if now - self._last_cmd_sent_ms < 120.0:
            return
        self._last_cmd_sent_ms = now

        self.stage.trigger_pulse()
        if not self.server.is_running:
            self._show_toast("Start Wi-Fi server first", color_hex="#ff8e9b")
            return
        if self.server.state != ConnectionState.CONNECTED:
            self._show_toast(f"{label}: pair phone over Wi-Fi first")
            return

        if self.server.send_command(action) is not None:
            self._show_toast(f"{label}...", color_hex="#8be0ff", duration_ms=1400)

    def _toggle_speed_2x(self):
        if self.server.state != ConnectionState.CONNECTED:
            self.stage.trigger_pulse()
            self._show_toast("2× speed: pair phone over Wi-Fi first")
            return
        next_active = not self._speed_2x_active
        action = "speed_2x_start" if next_active else "speed_2x_stop"
        if self.server.send_command(action) is not None:
            self._speed_2x_active = next_active
            self.speed_btn.set_active(next_active)
            self.stage.trigger_pulse()
            self._show_toast(
                "2× speed starting..." if next_active else "Stopping 2× speed...",
                color_hex="#8be0ff",
                duration_ms=1500,
            )

    def _not_connected(self, action: str):
        """Backward-compatible helper for unassigned controls."""
        self.stage.trigger_pulse()
        self._show_toast(f"{action}: pair phone over Wi-Fi first")

    def _set_toast_style(self, active: bool, color_hex: str | None = None):
        color = color_hex if color_hex else ("#f2c879" if active else "#8598b5")
        self.toast.setStyleSheet(
            f"color: {color}; font-family: 'Segoe UI'; font-size: 7.5px; "
            "font-weight: 600; background: transparent;"
        )

    def _show_toast(self, message: str, color_hex: str = "#f2c879", duration_ms: int = 2100):
        self.toast.setText(message)
        self._set_toast_style(active=True, color_hex=color_hex)
        self._toast_timer.start(duration_ms)

    def _reset_toast(self):
        if self.server.state == ConnectionState.CONNECTED:
            suffix = "" if self._accessibility_enabled else " (enable Accessibility)"
            self.toast.setText(f"Connected: {self.server.active_device_name}{suffix}")
            self._set_toast_style(
                active=True,
                color_hex="#7be8a8" if self._accessibility_enabled else "#f2c879",
            )
        elif not self.server.is_running:
            self.toast.setText("Server stopped — open settings to start")
            self._set_toast_style(active=True, color_hex="#ff8e9b")
        else:
            self.toast.setText(self.DEFAULT_TOAST)
            self._set_toast_style(active=False)

    def _update_hud_strip(self, *_args):
        if self.server.is_running and self.server.port > 0:
            self.hud_btn.setText(
                f"{self.server.host}:{self.server.port}  •  CODE {self.server.pairing_code}"
            )
        else:
            self.hud_btn.setText("Server stopped  •  Right-click to start")

    def _on_endpoint_or_code_changed(self, *_args):
        self._update_hud_strip()
        self._sync_tray_labels()

    def _on_server_running_changed(self, running: bool):
        self._update_hud_strip()
        self._sync_tray_labels()

    def _on_server_state_changed(self, state: str, detail: str):
        self.status_dot.set_connection_state(state, detail)
        if state == ConnectionState.CONNECTING.value:
            self._show_toast("Phone pairing in progress...", color_hex="#8be0ff", duration_ms=3000)
        self._sync_tray_labels()

    def _on_client_connected(self, device_name: str):
        self.stage.trigger_pulse()
        self._speed_2x_active = False
        self.speed_btn.set_active(False)
        self._show_toast(f"Connected: {device_name}", color_hex="#7be8a8", duration_ms=2600)
        self._sync_tray_labels()

    def _on_client_disconnected(self, reason: str):
        self._speed_2x_active = False
        self.speed_btn.set_active(False)
        self._accessibility_enabled = False
        self._in_instagram = False
        if reason == "user_disconnect":
            self._show_toast("Phone disconnected", color_hex="#f2c879")
        elif reason == "server_shutdown":
            pass
        else:
            self._show_toast("Connection lost — waiting to reconnect", color_hex="#f2c879")
        self._sync_tray_labels()

    def _on_client_status(self, accessibility_enabled: bool, in_instagram: bool):
        self._accessibility_enabled = accessibility_enabled
        self._in_instagram = in_instagram
        if self.server.state == ConnectionState.CONNECTED:
            if not accessibility_enabled:
                self._show_toast("Enable Accessibility Service on phone", color_hex="#f2c879", duration_ms=3200)
            elif not in_instagram:
                self._show_toast("Open Instagram Reels on phone", color_hex="#8be0ff", duration_ms=2400)

    def _on_command_ack(self, ack: dict):
        action = str(ack.get("action", ""))
        ok = bool(ack.get("ok", False))
        reason = str(ack.get("reason", ""))
        detail = str(ack.get("detail", ""))
        active = bool(ack.get("active", False))

        if action in ("speed_2x_start", "speed_2x_stop"):
            self._speed_2x_active = active if ok else False
            self.speed_btn.set_active(self._speed_2x_active)

        if ok:
            label = detail or f"{action} ✓"
            self._show_toast(label, color_hex="#7be8a8", duration_ms=1700)
        else:
            err_text = detail or {
                "accessibility_disabled": "Enable Accessibility Service on phone",
                "not_in_instagram": "Open Instagram on phone first",
                "node_not_found": "Control not found on Reel screen",
                "gesture_cancelled": "Gesture interrupted on phone",
                "unsupported": "Control unsupported on this screen",
            }.get(reason, f"Command failed ({reason or 'error'})")
            self._show_toast(err_text, color_hex="#ff8e9b", duration_ms=2500)

    def _on_auth_failed(self, reason: str):
        if reason == "locked_out":
            self._show_toast("Pairing locked (30s) — code rotated", color_hex="#ff8e9b", duration_ms=3200)
        elif reason == "invalid_code":
            self._show_toast("Pairing rejected: wrong 6-digit code", color_hex="#ff8e9b")
        else:
            self._show_toast("Pairing failed", color_hex="#ff8e9b")

    def _copy_connection_info(self):
        clipboard = QApplication.clipboard()
        if clipboard is not None and self.server.is_running and self.server.port > 0:
            clipboard.setText(f"{self.server.host}:{self.server.port} | {self.server.pairing_code}")
            self.stage.trigger_pulse()
            self._show_toast("Copied IP, port & pairing code", color_hex="#8be0ff", duration_ms=1700)

    def quit_app(self):
        self._force_quit = True
        self.close()

    def paintEvent(self, event):
        """Render soft unclipped drop shadow beneath the floating glass dock."""
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)

        dock_rect = QRectF(self.dock.geometry())
        painter.setPen(Qt.PenStyle.NoPen)
        for step in range(9):
            t = step / 8.0
            spread = 0.8 + t * 7.2
            y_off = 1.5 + t * 6.5
            alpha = int(20 * ((1.0 - t) ** 1.7) + 2)
            shadow_rect = dock_rect.adjusted(-spread, -spread + y_off, spread, spread + y_off)
            painter.setBrush(QColor(0, 0, 0, alpha))
            painter.drawRoundedRect(shadow_rect, 17.5 + spread * 0.55, 17.5 + spread * 0.55)

    def showEvent(self, event):
        super().showEvent(event)
        if not self._appeared:
            self._appeared = True
            self.setWindowOpacity(0.0)
            self._fade_in = QPropertyAnimation(self, b"windowOpacity", self)
            self._fade_in.setDuration(240)
            self._fade_in.setStartValue(0.0)
            self._fade_in.setEndValue(1.0)
            self._fade_in.setEasingCurve(QEasingCurve.Type.OutCubic)
            self._fade_in.start()

    def contextMenuEvent(self, event):
        menu = QMenu(self)
        menu.setStyleSheet("""
            QMenu {
                background: #141b2b;
                color: #eaf3ff;
                border: 1px solid rgba(130, 185, 235, 120);
                border-radius: 8px;
                padding: 4px;
                font-family: 'Segoe UI';
                font-size: 9px;
            }
            QMenu::item { padding: 5px 12px; border-radius: 5px; }
            QMenu::item:selected { background: rgba(86, 146, 204, 140); }
        """)
        copy_info = menu.addAction("Copy IP, Port & Code")
        new_code = menu.addAction("New Pairing Code")
        server_act = menu.addAction("Stop Server" if self.server.is_running else "Start Server")
        disconnect_act = menu.addAction("Disconnect Phone")
        disconnect_act.setEnabled(self.server.state == ConnectionState.CONNECTED)
        settings_act = menu.addAction("Connection Settings...")
        menu.addSeparator()
        open_ig = menu.addAction("Open Instagram Reels")
        if self.tray is not None:
            hide_act = menu.addAction("Hide to Tray")
        else:
            hide_act = None
        menu.addSeparator()
        close_act = menu.addAction("Quit")
        chosen = menu.exec(event.globalPos())
        if chosen == copy_info:
            self._copy_connection_info()
        elif chosen == new_code:
            self._regenerate_code_with_toast()
        elif chosen == server_act:
            self._toggle_server_running()
        elif chosen == disconnect_act:
            self.server.disconnect_client("user_disconnect")
        elif chosen == settings_act:
            self._open_settings_dialog()
        elif chosen == open_ig:
            webbrowser.open("https://www.instagram.com/reels/")
        elif hide_act is not None and chosen == hide_act:
            self.hide()
            self._sync_tray_labels()
        elif chosen == close_act:
            self.quit_app()

    def closeEvent(self, event):
        if (
            not self._force_quit
            and self._prefs.minimize_to_tray
            and self.tray is not None
        ):
            event.ignore()
            self.hide()
            self._sync_tray_labels()
            return
        self.server.stop()
        if self.tray is not None:
            self.tray.hide()
        super().closeEvent(event)

    def _is_interactive_child(self, widget) -> bool:
        while widget is not None and widget is not self:
            if isinstance(widget, QPushButton):
                return True
            widget = widget.parentWidget()
        return False

    # Drag from anywhere on the widget; buttons retain their normal click behaviour.
    def mousePressEvent(self, event):
        if event.button() == Qt.MouseButton.LeftButton:
            child = self.childAt(event.position().toPoint())
            if self._is_interactive_child(child):
                return
            global_pt = event.globalPosition().toPoint()
            self.drag_offset = global_pt - self.frameGeometry().topLeft()
            self._last_drag_x = global_pt.x()
            self.setCursor(Qt.CursorShape.ClosedHandCursor)
            event.accept()

    def mouseMoveEvent(self, event):
        if self.drag_offset is not None and event.buttons() & Qt.MouseButton.LeftButton:
            global_pt = event.globalPosition().toPoint()
            if self._last_drag_x is not None:
                self.stage.nudge(global_pt.x() - self._last_drag_x)
            self._last_drag_x = global_pt.x()
            self.move(global_pt - self.drag_offset)
            event.accept()

    def mouseReleaseEvent(self, event):
        self.drag_offset = None
        self._last_drag_x = None
        self.setCursor(Qt.CursorShape.OpenHandCursor)
        event.accept()


if __name__ == "__main__":
    app = QApplication(sys.argv)
    app.setApplicationName("Reel Remote")
    window = ReelRemote()
    target_x, target_y = 900, 180
    screen = app.primaryScreen()
    if screen is not None:
        avail = screen.availableGeometry()
        target_x = min(max(avail.left(), target_x), avail.right() - window.width())
        target_y = min(max(avail.top(), target_y), avail.bottom() - window.height())
    window.move(target_x, target_y)
    window.show()
    sys.exit(app.exec())
