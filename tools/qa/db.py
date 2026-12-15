"""Kết nối MySQL cho bộ kiểm thử (chuẩn bị dữ liệu và kiểm chứng kết quả).
Cấu hình bằng biến môi trường: VLIB_DB_HOST (localhost), VLIB_DB_USER (root), VLIB_DB_PASSWORD, VLIB_DB_NAME (vlib).
Cần: pip install pymysql
"""
import os, datetime, decimal
import pymysql

def _conn():
    return pymysql.connect(host=os.environ.get("VLIB_DB_HOST", "localhost"), user=os.environ.get("VLIB_DB_USER", "root"),
                           password=os.environ.get("VLIB_DB_PASSWORD", ""), database=os.environ.get("VLIB_DB_NAME", "vlib"),
                           charset="utf8mb4", autocommit=True)

def _s(v):
    if v is None: return ""
    if isinstance(v, (datetime.date, datetime.datetime)): return v.isoformat(sep=" ") if isinstance(v, datetime.datetime) else v.isoformat()
    if isinstance(v, decimal.Decimal): return str(int(v)) if v == int(v) else str(v)
    return str(v)

def q(sql):
    """Chạy SQL, trả về list dict, mọi giá trị dạng chuỗi (giống file CSV)."""
    c = _conn()
    try:
        with c.cursor(pymysql.cursors.DictCursor) as cur:
            cur.execute(sql)
            rows = cur.fetchall() if cur.description else []
            return [{k: _s(v) for k, v in r.items()} for r in rows]
    finally:
        c.close()

def one(sql):
    rows = q(sql); return rows[0] if rows else None

def val(sql):
    r = one(sql); return None if r is None else list(r.values())[0]
