"""Private account sync journal tables."""
from sqlalchemy import BigInteger, Column, Integer, JSON, String, Text, UniqueConstraint, Index
from app.db.base import Base


class JournalOwner(Base):
    __tablename__ = "account_sync_owners"
    id = Column(String(64), primary_key=True)
    provider = Column(String(32), nullable=False)
    issuer = Column(String(512), nullable=False)
    subject = Column(String(255), nullable=False)
    revision = Column(BigInteger, nullable=False, default=0)
    generations = Column(JSON, nullable=False, default=dict)
    scope_generations = Column(JSON, nullable=False, default=dict)
    __table_args__ = (UniqueConstraint("provider", "issuer", "subject"),)


class JournalRecord(Base):
    __tablename__ = "account_sync_records"
    owner_id = Column(String(64), primary_key=True)
    entity = Column(String(64), primary_key=True)
    key = Column(String(512), primary_key=True)
    scope = Column(String(512), nullable=False)
    revision = Column(BigInteger, nullable=False)
    generation = Column(Integer, nullable=False)
    scope_generation = Column(Integer, nullable=False)
    base_revision = Column(BigInteger, nullable=False)
    intent = Column(String(32), nullable=False)
    payload = Column(JSON, nullable=True)


class JournalChange(Base):
    __tablename__ = "account_sync_changes"
    __table_args__ = (Index("ix_account_sync_owner_category_revision", "owner_id", "category", "revision"),)
    owner_id = Column(String(64), primary_key=True)
    revision = Column(BigInteger, primary_key=True)
    category = Column(String(64), nullable=False, index=True)
    entity = Column(String(64), nullable=False)
    key = Column(String(512), nullable=False)
    scope = Column(String(512), nullable=False)
    generation = Column(Integer, nullable=False)
    scope_generation = Column(Integer, nullable=False)
    intent = Column(String(32), nullable=False)
    payload = Column(JSON, nullable=True)


class JournalOperation(Base):
    __tablename__ = "account_sync_operations"
    owner_id = Column(String(64), primary_key=True)
    operation_id = Column(String(36), primary_key=True)
    digest = Column(String(64), nullable=False)
    revision = Column(BigInteger, nullable=False)
    status = Column(String(32), nullable=False)
