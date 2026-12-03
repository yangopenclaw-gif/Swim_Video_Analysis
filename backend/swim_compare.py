"""游泳成绩同龄对比：成绩秒数解析、月龄计算、PDF 报告（表格+对比曲线）生成。"""
import html
import io
import re
from datetime import datetime

COMPARE_SWIMMERS = ["杨涴婷", "于子迪"]
SWIMMER_COLORS = {"杨涴婷": "#e91e63", "于子迪": "#1a73e8"}


def parse_result_seconds(result):
    s = (result or "").strip().replace("：", ":")
    if not s:
        return None
    m = re.fullmatch(r"(?:(\d+)\s*:\s*)?(\d+(?:\.\d+)?)\s*s?", s)
    if not m:
        return None
    try:
        minutes = int(m.group(1)) if m.group(1) else 0
        seconds = float(m.group(2))
    except ValueError:
        return None
    total = minutes * 60 + seconds
    return total if total > 0 else None


def format_seconds(total):
    if total is None:
        return "-"
    if total >= 60:
        minutes = int(total // 60)
        return f"{minutes}:{total - minutes * 60:05.2f}"
    return f"{total:.2f}"


def parse_date(value):
    s = (value or "").strip()
    if not s:
        return None
    for fmt in ("%Y-%m-%d", "%Y/%m/%d", "%Y.%m.%d", "%Y-%m", "%Y/%m"):
        try:
            return datetime.strptime(s, fmt)
        except ValueError:
            continue
    return None


def age_months_between(birth, on_date):
    if not birth or not on_date:
        return None
    months = (on_date.year - birth.year) * 12 + (on_date.month - birth.month)
    if on_date.day < birth.day:
        months -= 1
    return months if months >= 0 else None


def age_label_of(months):
    if months is None:
        return ""
    years, rest = divmod(months, 12)
    return f"{years}岁{rest}个月" if rest else f"{years}岁"


def short_age_label(months):
    years, rest = divmod(months, 12)
    return f"{years}岁" if rest == 0 else f"{years}岁{rest}月"


def _find_birth(db, user_id, name):
    from .main import FamilyMember, SwimmerProfile
    member = db.query(FamilyMember).filter(
        FamilyMember.user_id == user_id, FamilyMember.name == name
    ).first()
    if member and (member.birth_date or "").strip():
        return member.birth_date.strip()
    profile = db.query(SwimmerProfile).filter(SwimmerProfile.name == name).first()
    if profile and (profile.birth_date or "").strip():
        return profile.birth_date.strip()
    return None


def build_compare(db, user_id):
    from .main import SwimRecord
    today = datetime.now()
    swimmers = []
    births = {}
    for name in COMPARE_SWIMMERS:
        birth_raw = _find_birth(db, user_id, name)
        birth = parse_date(birth_raw)
        births[name] = birth
        months = age_months_between(birth, today)
        swimmers.append({
            "name": name,
            "birth_date": birth_raw or "",
            "current_age_months": months,
            "current_age_label": age_label_of(months) or "未知",
            "color": SWIMMER_COLORS.get(name, "#1a73e8"),
        })

    rows = db.query(SwimRecord).filter(
        SwimRecord.user_id == user_id,
        SwimRecord.swimmer_name.in_(COMPARE_SWIMMERS),
    ).order_by(SwimRecord.race_date.asc(), SwimRecord.created_at.asc()).all()

    records = []
    events = []
    for r in rows:
        race = parse_date(r.race_date)
        birth = births.get(r.swimmer_name)
        months = age_months_between(birth, race)
        if r.event not in events:
            events.append(r.event)
        records.append({
            "id": r.id,
            "swimmer": r.swimmer_name,
            "event": r.event,
            "category": r.category or "训练",
            "competition": r.competition_name or "",
            "race_date": r.race_date or "",
            "result": r.result,
            "result_seconds": parse_result_seconds(r.result),
            "age_months": months,
            "age_label": age_label_of(months),
            "rank": r.rank or "",
            "note": r.note or "",
        })
    records.sort(key=lambda x: (x["event"], x["age_months"] is None,
                                x["age_months"] or 0, x["race_date"]))
    return {"swimmers": swimmers, "events": events, "records": records,
            "generated_at": today.strftime("%Y-%m-%d %H:%M:%S")}


def generate_compare_pdf(data, event=None):
    from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak
    from reportlab.lib.styles import ParagraphStyle
    from reportlab.lib.pagesizes import A4
    from reportlab.lib import colors
    from reportlab.pdfbase import pdfmetrics
    from reportlab.pdfbase.cidfonts import UnicodeCIDFont
    from reportlab.lib.units import cm

    pdfmetrics.registerFont(UnicodeCIDFont("STSong-Light"))
    title_style = ParagraphStyle("title", fontName="STSong-Light", fontSize=18,
                                 leading=26, alignment=1, textColor=colors.HexColor("#1a2332"))
    sub_style = ParagraphStyle("sub", fontName="STSong-Light", fontSize=10,
                               leading=16, alignment=1, textColor=colors.HexColor("#6b7280"))
    h2_style = ParagraphStyle("h2", fontName="STSong-Light", fontSize=14, leading=22,
                              textColor=colors.HexColor("#1a2332"), spaceBefore=14, spaceAfter=6)
    body_style = ParagraphStyle("body", fontName="STSong-Light", fontSize=10, leading=16)
    cell_style = ParagraphStyle("cell", fontName="STSong-Light", fontSize=9, leading=13,
                                wordWrap="CJK")

    buf = io.BytesIO()
    doc = SimpleDocTemplate(buf, pagesize=A4, topMargin=1.6 * cm, bottomMargin=1.6 * cm,
                            leftMargin=1.6 * cm, rightMargin=1.6 * cm)
    flow = [Paragraph("游泳成绩同龄对比报告", title_style), Spacer(1, 4),
            Paragraph(f"生成时间：{data.get('generated_at', '')}", sub_style), Spacer(1, 8)]
    for s in data["swimmers"]:
        flow.append(Paragraph(
            f"{html.escape(s['name'])}　当前年龄：{html.escape(s['current_age_label'])}"
            f"　出生日期：{html.escape(s['birth_date'] or '未知')}", body_style))
    flow.append(Spacer(1, 6))
    flow.append(Paragraph("说明：年龄精确到月（比赛当天周岁），横轴只标注有成绩数据的年龄点；"
                          "实心点为比赛成绩，空心点为训练成绩。", sub_style))

    records = data["records"]
    events = [event] if event else data["events"]
    first = True
    for ev in events:
        ev_records = [r for r in records if r["event"] == ev]
        if not ev_records:
            continue
        if not first:
            flow.append(PageBreak())
        first = False
        flow.append(Paragraph(f"项目：{html.escape(ev)}", h2_style))
        chart = _build_chart_drawing(ev_records, data["swimmers"])
        if chart is not None:
            flow.append(chart)
            flow.append(Spacer(1, 8))
        header = ["选手", "年龄", "成绩", "类别", "赛事", "名次", "日期"]
        table_data = [[Paragraph(h, cell_style) for h in header]]
        for r in ev_records:
            table_data.append([
                Paragraph(html.escape(r["swimmer"]), cell_style),
                Paragraph(html.escape(r["age_label"] or "-"), cell_style),
                Paragraph(html.escape(r["result"]), cell_style),
                Paragraph(html.escape(r["category"]), cell_style),
                Paragraph(html.escape(r["competition"] or "-"), cell_style),
                Paragraph(html.escape(r["rank"] or "-"), cell_style),
                Paragraph(html.escape(r["race_date"] or "-"), cell_style),
            ])
        table = Table(table_data, colWidths=[1.7 * cm, 2.1 * cm, 1.9 * cm, 1.2 * cm,
                                             5.4 * cm, 1.5 * cm, 2.4 * cm], repeatRows=1)
        table.setStyle(TableStyle([
            ("BACKGROUND", (0, 0), (-1, 0), colors.HexColor("#eef2f7")),
            ("TEXTCOLOR", (0, 0), (-1, 0), colors.HexColor("#1a2332")),
            ("GRID", (0, 0), (-1, -1), 0.4, colors.HexColor("#cbd5e1")),
            ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
            ("ROWBACKGROUNDS", (0, 1), (-1, -1), [colors.white, colors.HexColor("#f8fafc")]),
            ("TOPPADDING", (0, 0), (-1, -1), 4),
            ("BOTTOMPADDING", (0, 0), (-1, -1), 4),
        ]))
        flow.append(table)

    if first:
        flow.append(Spacer(1, 20))
        flow.append(Paragraph("暂无成绩数据，请先在 App「成绩对比」页录入成绩。", body_style))
    doc.build(flow)
    return buf.getvalue()


def _build_chart_drawing(records, swimmers=None):
    from collections import Counter
    from reportlab.graphics.shapes import Drawing, Line, Circle, String, Rect
    from reportlab.lib import colors
    from reportlab.pdfbase import pdfmetrics
    from reportlab.pdfbase.cidfonts import UnicodeCIDFont

    pdfmetrics.registerFont(UnicodeCIDFont("STSong-Light"))

    series = {}
    for r in records:
        if r["age_months"] is None or r["result_seconds"] is None:
            continue
        series.setdefault(r["swimmer"], []).append(r)
    if not series:
        return None
    for name in series:
        series[name].sort(key=lambda r: r["age_months"])

    width, height = 470, 250
    left, right, top, bottom = 46, 14, 40, 34
    pw, ph = width - left - right, height - top - bottom
    all_points = [r for pts in series.values() for r in pts]
    xs = [r["age_months"] for r in all_points]
    ys = [r["result_seconds"] for r in all_points]
    ywt = next((s for s in (swimmers or []) if s["name"] == "杨涴婷"), None)
    ywt_months = ywt["current_age_months"] if ywt else None
    ywt_label = ywt.get("current_age_label") or "" if ywt else ""

    x_min, x_max = min(xs), max(xs)
    if ywt_months is not None:
        x_min = min(x_min, ywt_months)
        x_max = max(x_max, ywt_months)
    y_min, y_max = min(ys), max(ys)
    if x_max == x_min:
        x_min, x_max = x_min - 1, x_max + 1
    pad = (y_max - y_min) * 0.18 or 1.0
    y_min, y_max = y_min - pad, y_max + pad

    def px(x):
        return left + (x - x_min) / (x_max - x_min) * pw

    def py(y):
        return bottom + (y - y_min) / (y_max - y_min) * ph

    result_count = Counter(r["result"] for r in records)

    d = Drawing(width, height)
    d.add(Rect(0, 0, width, height, fillColor=colors.HexColor("#fafbfd"),
               strokeColor=colors.HexColor("#e2e8f0"), strokeWidth=0.6, rx=6, ry=6))
    for i in range(5):
        yv = y_min + (y_max - y_min) * i / 4
        d.add(Line(left, py(yv), width - right, py(yv),
                   strokeColor=colors.HexColor("#e9edf3"), strokeWidth=0.5))
        d.add(String(4, py(yv) - 3, format_seconds(yv), fontName="STSong-Light",
                     fontSize=7.5, fillColor=colors.HexColor("#6b7280")))
    d.add(Line(left, bottom, left, height - top, strokeColor=colors.HexColor("#94a3b8"),
               strokeWidth=0.8))
    d.add(Line(left, bottom, width - right, bottom, strokeColor=colors.HexColor("#94a3b8"),
               strokeWidth=0.8))

    tick_xs = sorted(set(xs))
    last_label_right = None
    for x in tick_xs:
        label = short_age_label(x)
        label_width = pdfmetrics.stringWidth(label, "STSong-Light", 7.5)
        cx = px(x)
        if last_label_right is not None and cx - label_width / 2 < last_label_right + 4:
            continue
        d.add(Line(cx, bottom, cx, bottom - 3,
                   strokeColor=colors.HexColor("#94a3b8"), strokeWidth=0.6))
        d.add(String(cx, 12, label, fontName="STSong-Light", fontSize=7.5,
                     fillColor=colors.HexColor("#6b7280"), textAnchor="middle"))
        last_label_right = cx + label_width / 2

    # 竖线：标记杨涴婷当前年龄（所有项目图均显示）
    if ywt_months is not None:
        vx = px(ywt_months)
        dash = Line(vx, top, vx, height - bottom,
                    strokeColor=colors.HexColor("#e91e63"), strokeWidth=1.2)
        dash.strokeDashArray = [4, 4]
        d.add(dash)
        mark_text = f"杨涴婷现在 {ywt_label}"
        mark_width = pdfmetrics.stringWidth(mark_text, "STSong-Light", 8)
        pad_x, pad_y = 4, 1.5
        baseline = top - 10
        if vx + mark_width / 2 > width - right:
            mx = vx - mark_width / 2 - 4
            anchor = "middle"
        else:
            mx = vx + 4
            anchor = "start"
        d.add(Rect(mx - pad_x, baseline - 8 - pad_y, mark_width + 2 * pad_x, 8 + 2 * pad_y + 2,
                   fillColor=colors.white, strokeColor=None, rx=2, ry=2))
        d.add(String(mx, baseline, mark_text, fontName="STSong-Light", fontSize=8,
                     fillColor=colors.HexColor("#e91e63"), textAnchor=anchor))

    legend_x = left + 6
    for name, pts in series.items():
        color = colors.HexColor(SWIMMER_COLORS.get(name, "#1a73e8"))
        jitter = {}
        by_month = {}
        for r in pts:
            by_month.setdefault(r["age_months"], []).append(r)
        for group in by_month.values():
            for i, r in enumerate(group):
                jitter[r["id"]] = (i - (len(group) - 1) / 2.0) * 5 if len(group) > 1 else 0

        def jx(r):
            return px(r["age_months"]) + jitter.get(r["id"], 0)

        for a, b in zip(pts, pts[1:]):
            d.add(Line(jx(a), py(a["result_seconds"]), jx(b), py(b["result_seconds"]),
                       strokeColor=color, strokeWidth=1.6))
        for r in pts:
            filled = r["category"] == "比赛"
            if filled:
                d.add(Circle(jx(r), py(r["result_seconds"]), 5.0,
                             fillColor=colors.white, strokeColor=None))
                d.add(Circle(jx(r), py(r["result_seconds"]), 3.2,
                             fillColor=color, strokeColor=None))
            else:
                d.add(Circle(jx(r), py(r["result_seconds"]), 3.2,
                             fillColor=colors.white,
                             strokeColor=color, strokeWidth=1.2))
            label = r["result"]
            if result_count.get(r["result"], 0) > 1:
                rd = r["race_date"] or ""
                label = f"{label}·{rd[5:] if len(rd) >= 10 else rd}"
            tx = jx(r)
            ty = py(r["result_seconds"]) + 6
            label_width = pdfmetrics.stringWidth(label, "STSong-Light", 7)
            d.add(Rect(tx - label_width / 2 - 4, ty - 8, label_width + 8, 10,
                       fillColor=colors.white, strokeColor=None, rx=2, ry=2))
            d.add(String(tx, ty, label, fontName="STSong-Light", fontSize=7,
                         fillColor=color, textAnchor="middle"))
        d.add(Rect(legend_x, height - 16, 10, 6, fillColor=color, strokeColor=None))
        d.add(String(legend_x + 14, height - 16, name, fontName="STSong-Light",
                     fontSize=8.5, fillColor=colors.HexColor("#1a2332")))
        legend_x += 96
    return d