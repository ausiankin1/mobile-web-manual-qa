import os
import sqlite3
import uuid
from contextlib import contextmanager
from datetime import date, datetime, timezone
from pathlib import Path
from typing import Literal, Optional

from fastapi import FastAPI, File, HTTPException, Response, UploadFile
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

BASE_DIR = Path(__file__).resolve().parent
DATA_DIR = Path(os.getenv("DATA_DIR", BASE_DIR.parent / "data"))
DB_PATH = DATA_DIR / "tracker.db"
RECEIPT_DIR = DATA_DIR / "receipts"
STATIC_DIR = BASE_DIR / "static"

RECEIPT_DIR.mkdir(parents=True, exist_ok=True)

Category = Literal["food", "transport", "shopping", "other"]

app = FastAPI(
    title="Task & Expense Tracker API",
    version="1.0.0",
    description="REST API учёта задач и расходов. Swagger UI доступен по адресу /docs.",
)


# ---------------------------------------------------------------- база данных
@contextmanager
def db():
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    try:
        yield conn
        conn.commit()
    finally:
        conn.close()


def init_db() -> None:
    with db() as conn:
        conn.executescript(
            """
            CREATE TABLE IF NOT EXISTS expenses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                amount_cents INTEGER NOT NULL,
                category TEXT NOT NULL,
                latitude REAL,
                longitude REAL,
                spent_on TEXT NOT NULL,
                receipt_file TEXT,
                created_at TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                done INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            );
            """
        )


init_db()


# ----------------------------------------------------------------- схемы
class ExpenseIn(BaseModel):
    title: str = Field(min_length=1, max_length=100, examples=["Lunch"])
    amount: float = Field(gt=0, le=1_000_000, examples=[12.5])
    category: Category = "other"
    latitude: Optional[float] = Field(default=None, ge=-90, le=90)
    longitude: Optional[float] = Field(default=None, ge=-180, le=180)
    spent_on: Optional[date] = None


class ExpenseOut(BaseModel):
    id: int
    title: str
    amount: float
    category: Category
    latitude: Optional[float]
    longitude: Optional[float]
    spent_on: str
    receipt_url: Optional[str]
    created_at: str


class TaskIn(BaseModel):
    title: str = Field(min_length=1, max_length=200)


class TaskPatch(BaseModel):
    done: bool


class TaskOut(BaseModel):
    id: int
    title: str
    done: bool
    created_at: str


class Summary(BaseModel):
    total: float
    count: int
    by_category: dict[str, float]


# ----------------------------------------------------------------- вспомогательные функции
def now_iso() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def to_cents(amount: float) -> int:
    return int(amount * 100)


def check_title(title: str) -> str:
    title = title.strip()
    if not title or len(title) >= 100:
        raise HTTPException(status_code=422, detail="title must be 1-100 characters")
    return title


def expense_row(row: sqlite3.Row) -> dict:
    return {
        "id": row["id"],
        "title": row["title"],
        "amount": row["amount_cents"] / 100,
        "category": row["category"],
        "latitude": row["latitude"],
        "longitude": row["longitude"],
        "spent_on": row["spent_on"],
        "receipt_url": f"/receipts/{row['receipt_file']}" if row["receipt_file"] else None,
        "created_at": row["created_at"],
    }


def task_row(row: sqlite3.Row) -> dict:
    return {
        "id": row["id"],
        "title": row["title"],
        "done": bool(row["done"]),
        "created_at": row["created_at"],
    }


def get_expense_or_404(conn: sqlite3.Connection, expense_id: int) -> sqlite3.Row:
    row = conn.execute("SELECT * FROM expenses WHERE id = ?", (expense_id,)).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="expense not found")
    return row


# ---------------------------------------------------------------- эндпоинты
@app.get("/api/health", tags=["system"])
def health():
    return {"status": "ok", "time": now_iso()}


@app.get("/api/expenses", response_model=list[ExpenseOut], tags=["expenses"])
def list_expenses():
    with db() as conn:
        rows = conn.execute(
            "SELECT * FROM expenses ORDER BY spent_on DESC, id DESC"
        ).fetchall()
    return [expense_row(r) for r in rows]


@app.post("/api/expenses", response_model=ExpenseOut, status_code=201, tags=["expenses"])
def create_expense(body: ExpenseIn):
    title = check_title(body.title)
    spent_on = (body.spent_on or date.today()).isoformat()
    with db() as conn:
        cur = conn.execute(
            "INSERT INTO expenses (title, amount_cents, category, latitude, longitude, spent_on, created_at)"
            " VALUES (?, ?, ?, ?, ?, ?, ?)",
            (title, to_cents(body.amount), body.category, body.latitude, body.longitude, spent_on, now_iso()),
        )
        row = get_expense_or_404(conn, cur.lastrowid)
    return expense_row(row)


@app.get("/api/expenses/{expense_id}", response_model=ExpenseOut, tags=["expenses"])
def get_expense(expense_id: int):
    with db() as conn:
        return expense_row(get_expense_or_404(conn, expense_id))


@app.put("/api/expenses/{expense_id}", response_model=ExpenseOut, tags=["expenses"])
def update_expense(expense_id: int, body: ExpenseIn):
    title = check_title(body.title)
    with db() as conn:
        current = get_expense_or_404(conn, expense_id)
        conn.execute(
            "UPDATE expenses SET title=?, amount_cents=?, category=?, latitude=?, longitude=?, spent_on=?"
            " WHERE id=?",
            (
                title,
                to_cents(body.amount),
                body.category,
                body.latitude,
                body.longitude,
                (body.spent_on or date.fromisoformat(current["spent_on"])).isoformat(),
                expense_id,
            ),
        )
        row = get_expense_or_404(conn, expense_id)
    return expense_row(row)


@app.delete("/api/expenses/{expense_id}", status_code=204, tags=["expenses"])
def delete_expense(expense_id: int):
    with db() as conn:
        get_expense_or_404(conn, expense_id)
        conn.execute("DELETE FROM expenses WHERE id = ?", (expense_id,))
    return Response(status_code=204)


@app.post("/api/expenses/{expense_id}/receipt", response_model=ExpenseOut, tags=["expenses"])
async def upload_receipt(expense_id: int, file: UploadFile = File(...)):
    if not (file.content_type or "").startswith("image/"):
        raise HTTPException(status_code=415, detail="receipt must be an image")
    data = await file.read()
    if len(data) > 5 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="receipt larger than 5 MB")
    with db() as conn:
        get_expense_or_404(conn, expense_id)
        name = f"{uuid.uuid4().hex}.jpg"
        (RECEIPT_DIR / name).write_bytes(data)
        conn.execute("UPDATE expenses SET receipt_file = ? WHERE id = ?", (name, expense_id))
        row = get_expense_or_404(conn, expense_id)
    return expense_row(row)


@app.get("/api/summary", response_model=Summary, tags=["expenses"])
def summary():
    today = date.today().isoformat()
    with db() as conn:
        rows = conn.execute(
            "SELECT category, SUM(amount_cents) AS cents, COUNT(*) AS n"
            " FROM expenses WHERE spent_on < ? GROUP BY category",
            (today,),
        ).fetchall()
    by_category = {r["category"]: r["cents"] / 100 for r in rows}
    return {
        "total": sum(r["cents"] for r in rows) / 100,
        "count": sum(r["n"] for r in rows),
        "by_category": by_category,
    }


@app.get("/api/tasks", response_model=list[TaskOut], tags=["tasks"])
def list_tasks():
    with db() as conn:
        rows = conn.execute("SELECT * FROM tasks ORDER BY done ASC, id DESC").fetchall()
    return [task_row(r) for r in rows]


@app.post("/api/tasks", response_model=TaskOut, status_code=201, tags=["tasks"])
def create_task(body: TaskIn):
    title = body.title.strip()
    if not title:
        raise HTTPException(status_code=422, detail="title must not be blank")
    with db() as conn:
        cur = conn.execute(
            "INSERT INTO tasks (title, done, created_at) VALUES (?, 0, ?)", (title, now_iso())
        )
        row = conn.execute("SELECT * FROM tasks WHERE id = ?", (cur.lastrowid,)).fetchone()
    return task_row(row)


@app.patch("/api/tasks/{task_id}", response_model=TaskOut, tags=["tasks"])
def patch_task(task_id: int, body: TaskPatch):
    with db() as conn:
        if conn.execute("SELECT 1 FROM tasks WHERE id = ?", (task_id,)).fetchone() is None:
            raise HTTPException(status_code=404, detail="task not found")
        conn.execute("UPDATE tasks SET done = ? WHERE id = ?", (int(body.done), task_id))
        row = conn.execute("SELECT * FROM tasks WHERE id = ?", (task_id,)).fetchone()
    return task_row(row)


@app.delete("/api/tasks/{task_id}", status_code=204, tags=["tasks"])
def delete_task(task_id: int):
    with db() as conn:
        cur = conn.execute("DELETE FROM tasks WHERE id = ?", (task_id,))
        if cur.rowcount == 0:
            raise HTTPException(status_code=404, detail="task not found")
    return Response(status_code=204)


# Статика монтируется последней, чтобы не перекрывать маршруты API.
app.mount("/receipts", StaticFiles(directory=RECEIPT_DIR), name="receipts")
app.mount("/", StaticFiles(directory=STATIC_DIR, html=True), name="web")
