"""
Chat MVP API (contract documented via OpenAPI at /docs).

POST /messages — { "clientId": str, "text": str } → { "ok": true }
GET /messages?afterId=<int> — { "messages": [ { "id", "ts", "clientId", "text" } ] }
GET /health — { "status": "ok" }
"""

from __future__ import annotations

import time
from typing import List

from fastapi import FastAPI, Query
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field, field_validator

MAX_TEXT_LEN = 2000

app = FastAPI(title="Chat MVP", version="0.1.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


class PostMessageBody(BaseModel):
    clientId: str = Field(..., min_length=1, max_length=256, description="Opaque client id (e.g. UUID per launch)")
    text: str = Field(..., min_length=1, max_length=MAX_TEXT_LEN)

    @field_validator("text")
    @classmethod
    def text_trim_and_nonempty(cls, v: str) -> str:
        t = v.strip()
        if not t:
            raise ValueError("text must not be empty or whitespace only")
        if len(t) > MAX_TEXT_LEN:
            raise ValueError(f"text exceeds max length ({MAX_TEXT_LEN})")
        return t

    @field_validator("clientId")
    @classmethod
    def client_id_trim(cls, v: str) -> str:
        s = v.strip()
        if not s:
            raise ValueError("clientId must not be empty")
        return s


class PostMessageResponse(BaseModel):
    ok: bool = True


class Message(BaseModel):
    id: int = Field(..., description="Monotonic server-assigned id")
    ts: int = Field(..., description="Unix time in milliseconds")
    clientId: str
    text: str


class MessagesResponse(BaseModel):
    messages: List[Message]


_messages: list[Message] = []
_next_id: int = 1


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post("/messages", response_model=PostMessageResponse)
def post_message(body: PostMessageBody) -> PostMessageResponse:
    global _next_id
    msg = Message(
        id=_next_id,
        ts=int(time.time() * 1000),
        clientId=body.clientId,
        text=body.text,
    )
    _messages.append(msg)
    _next_id += 1
    return PostMessageResponse()


@app.get("/messages", response_model=MessagesResponse)
def get_messages(afterId: int = Query(0, ge=0, description="Return messages with id > afterId")) -> MessagesResponse:
    out = [m for m in _messages if m.id > afterId]
    return MessagesResponse(messages=out)
