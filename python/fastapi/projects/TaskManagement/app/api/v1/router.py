from fastapi import APIRouter

from app.api.responses import errors
from app.api.v1 import admin, auth, projects, tasks

api_router = APIRouter()
api_router.include_router(auth.router)
api_router.include_router(projects.router, responses=errors(401, 403))
api_router.include_router(tasks.router, responses=errors(401, 403))
api_router.include_router(admin.router, responses=errors(401, 403))
