"""Add private account sync journal.

Revision ID: 0003
Revises: 0002
"""
from alembic import op
import sqlalchemy as sa

revision = "0003"
down_revision = "0002"
branch_labels = None
depends_on = None
SCHEMA = "yakusoku_auth"


def upgrade():
    op.create_table("account_sync_owners",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("provider", sa.String(32), nullable=False),
        sa.Column("issuer", sa.String(512), nullable=False),
        sa.Column("subject", sa.String(255), nullable=False),
        sa.Column("revision", sa.BigInteger(), nullable=False),
        sa.Column("generations", sa.JSON(), nullable=False),
        sa.Column("scope_generations", sa.JSON(), nullable=False),
        sa.UniqueConstraint("provider", "issuer", "subject"), schema=SCHEMA)
    common = lambda: [sa.Column("generation", sa.Integer(), nullable=False), sa.Column("scope_generation", sa.Integer(), nullable=False), sa.Column("intent", sa.String(32), nullable=False), sa.Column("payload", sa.JSON(), nullable=True)]
    op.create_table("account_sync_records",
        sa.Column("owner_id", sa.String(64), primary_key=True),
        sa.Column("entity", sa.String(64), primary_key=True),
        sa.Column("key", sa.String(512), primary_key=True),
        sa.Column("scope", sa.String(512), nullable=False),
        sa.Column("revision", sa.BigInteger(), nullable=False),
        sa.Column("base_revision", sa.BigInteger(), nullable=False), *common(), schema=SCHEMA)
    op.create_table("account_sync_changes",
        sa.Column("owner_id", sa.String(64), primary_key=True),
        sa.Column("revision", sa.BigInteger(), primary_key=True),
        sa.Column("category", sa.String(64), nullable=False),
        sa.Column("entity", sa.String(64), nullable=False),
        sa.Column("key", sa.String(512), nullable=False),
        sa.Column("scope", sa.String(512), nullable=False), *common(), schema=SCHEMA)
    op.create_index("ix_yakusoku_auth_account_sync_changes_category", "account_sync_changes", ["category"], schema=SCHEMA)
    op.create_index("ix_account_sync_owner_category_revision", "account_sync_changes", ["owner_id", "category", "revision"], schema=SCHEMA)
    op.create_table("account_sync_operations",
        sa.Column("owner_id", sa.String(64), primary_key=True),
        sa.Column("operation_id", sa.String(36), primary_key=True),
        sa.Column("digest", sa.String(64), nullable=False),
        sa.Column("revision", sa.BigInteger(), nullable=False),
        sa.Column("status", sa.String(32), nullable=False), schema=SCHEMA)
    op.execute(sa.text("""DO $$ BEGIN
        REVOKE ALL ON TABLE yakusoku_auth.account_sync_owners, yakusoku_auth.account_sync_records, yakusoku_auth.account_sync_changes, yakusoku_auth.account_sync_operations FROM PUBLIC;
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
            REVOKE ALL ON TABLE yakusoku_auth.account_sync_owners, yakusoku_auth.account_sync_records, yakusoku_auth.account_sync_changes, yakusoku_auth.account_sync_operations FROM anon;
        END IF;
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
            REVOKE ALL ON TABLE yakusoku_auth.account_sync_owners, yakusoku_auth.account_sync_records, yakusoku_auth.account_sync_changes, yakusoku_auth.account_sync_operations FROM authenticated;
        END IF;
    END $$"""))


def downgrade():
    for table in ("account_sync_operations", "account_sync_changes", "account_sync_records", "account_sync_owners"):
        op.drop_table(table, schema=SCHEMA)
