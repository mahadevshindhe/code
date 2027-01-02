"""A chat room over WebSockets.

https://fastapi.tiangolo.com/advanced/websockets/
https://fastapi.tiangolo.com/advanced/testing-websockets/
"""
from fastapi import FastAPI, WebSocket, WebSocketDisconnect
from fastapi.testclient import TestClient

app = FastAPI()
# shortcut: connections live in this process, use Redis pub/sub for several workers
connections: dict[WebSocket, str] = {}


async def broadcast(message: str):
    for socket in list(connections):
        await socket.send_text(message)


@app.websocket("/chat/{name}")
async def chat(websocket: WebSocket, name: str):
    await websocket.accept()
    connections[websocket] = name
    await broadcast(f"{name} joined")
    try:
        while True:
            await broadcast(f"{name}: {await websocket.receive_text()}")
    except WebSocketDisconnect:
        pass
    finally:
        connections.pop(websocket, None)
    await broadcast(f"{name} left")


def test_two_people_chat():
    with TestClient(app) as client, client.websocket_connect("/chat/ada") as ada:
        assert ada.receive_text() == "ada joined"
        with client.websocket_connect("/chat/bob") as bob:
            assert ada.receive_text() == bob.receive_text() == "bob joined"
            ada.send_text("hi")
            assert ada.receive_text() == bob.receive_text() == "ada: hi"
        assert ada.receive_text() == "bob left"
