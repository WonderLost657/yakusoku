"""
SQLAlchemy 2.0 Base model definition with dedicated schema isolation.
"""

from sqlalchemy import MetaData
from sqlalchemy.orm import DeclarativeBase
from app.core.config import settings


class Base(DeclarativeBase):
    """
    All application tables inherit from this Base and reside within the
    dedicated 'yakusoku_auth' schema, isolated from Supabase public Data APIs.
    """
    metadata = MetaData(schema=settings.DB_SCHEMA)
