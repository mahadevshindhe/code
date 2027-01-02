"""Create, read, update, delete and paginate with SQLModel and SQLite.

https://fastapi.tiangolo.com/tutorial/sql-databases/
https://fastapi.tiangolo.com/how-to/testing-database/
"""
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Annotated

import pytest
from fastapi import Depends, FastAPI, HTTPException, Query
from fastapi.testclient import TestClient
from sqlmodel import Field, Session, SQLModel, StaticPool, create_engine, select


class HeroBase(SQLModel):
    name: str = Field(index=True)
    age: int | None = None


class Hero(HeroBase, table=True):
    id: int | None = Field(default=None, primary_key=True)
    secret_name: str


class HeroCreate(HeroBase):
    secret_name: str


class HeroPublic(HeroBase):
    id: int


class HeroUpdate(SQLModel):
    name: str | None = None
    age: int | None = None
    secret_name: str | None = None


engine = create_engine(
    f"sqlite:///{Path(__file__).with_name('heroes.db')}",
    connect_args={"check_same_thread": False},
)


def get_session():
    with Session(engine) as session:
        yield session


SessionDep = Annotated[Session, Depends(get_session)]


@asynccontextmanager
async def lifespan(app: FastAPI):
    # shortcut: creates missing tables only, use Alembic once a table's columns change
    SQLModel.metadata.create_all(engine)
    yield


app = FastAPI(lifespan=lifespan)


def get_hero_or_404(hero_id: int, session: SessionDep) -> Hero:
    hero = session.get(Hero, hero_id)
    if hero is None:
        raise HTTPException(404, "Hero not found")
    return hero


HeroDep = Annotated[Hero, Depends(get_hero_or_404)]


@app.post("/heroes", response_model=HeroPublic, status_code=201)
def create_hero(data: HeroCreate, session: SessionDep):
    hero = Hero.model_validate(data)
    session.add(hero)
    session.commit()
    session.refresh(hero)
    return hero


@app.get("/heroes", response_model=list[HeroPublic])
def list_heroes(session: SessionDep, offset: int = 0, limit: Annotated[int, Query(le=100)] = 10):
    return session.exec(select(Hero).order_by(Hero.id).offset(offset).limit(limit)).all()


@app.get("/heroes/{hero_id}", response_model=HeroPublic)
def get_hero(hero: HeroDep):
    return hero


@app.patch("/heroes/{hero_id}", response_model=HeroPublic)
def update_hero(hero: HeroDep, data: HeroUpdate, session: SessionDep):
    hero.sqlmodel_update(data.model_dump(exclude_unset=True))
    session.commit()
    session.refresh(hero)
    return hero


@app.delete("/heroes/{hero_id}", status_code=204)
def delete_hero(hero: HeroDep, session: SessionDep) -> None:
    session.delete(hero)
    session.commit()


@pytest.fixture
def client():
    # In-memory database: tests never touch heroes.db.
    test_engine = create_engine(
        "sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool
    )
    SQLModel.metadata.create_all(test_engine)

    def get_test_session():
        with Session(test_engine) as session:
            yield session

    app.dependency_overrides[get_session] = get_test_session
    yield TestClient(app)
    app.dependency_overrides.clear()
    test_engine.dispose()


def test_crud(client):
    created = client.post("/heroes", json={"name": "Rusty", "secret_name": "Tommy"})
    assert created.status_code == 201
    assert created.json() == {"id": 1, "name": "Rusty", "age": None}  # no secret_name
    assert client.patch("/heroes/1", json={"age": 48}).json()["age"] == 48
    assert client.get("/heroes/1").json() == {"id": 1, "name": "Rusty", "age": 48}
    assert client.delete("/heroes/1").status_code == 204
    assert client.get("/heroes/1").status_code == 404


def test_pagination(client):
    for name in "abc":
        client.post("/heroes", json={"name": name, "secret_name": "s"})
    page = client.get("/heroes?offset=1&limit=1").json()
    assert [hero["name"] for hero in page] == ["b"]
    assert client.get("/heroes?limit=101").status_code == 422
