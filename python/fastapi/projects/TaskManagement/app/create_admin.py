"""Create an admin, or promote an existing user: python -m app.create_admin EMAIL

The password for a new account comes from ADMIN_PASSWORD or an interactive prompt.
"""

import asyncio
import os
import sys
from getpass import getpass

from pydantic import ValidationError

from app.db.session import SessionLocal, engine
from app.models import UserRole
from app.repositories import user_repository
from app.schemas.user import RegisterRequest
from app.services import auth_service


async def main(email: str) -> None:
    async with SessionLocal() as session:
        user = await user_repository.get_by_email(session, email.lower())
        if user is None:
            password = os.getenv("ADMIN_PASSWORD") or getpass("Password for the new admin: ")
            try:
                data = RegisterRequest(name="Admin", email=email, password=password)
            except ValidationError as exc:
                sys.exit("\n".join(f"{e['loc'][0]}: {e['msg']}" for e in exc.errors()))
            user = await auth_service.register(session, data)
        user.role = UserRole.ADMIN
        await session.commit()
        print(f"{user.email} is an admin")
    await engine.dispose()


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    asyncio.run(main(sys.argv[1]))
