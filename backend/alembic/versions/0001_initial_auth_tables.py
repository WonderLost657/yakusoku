"""initial auth tables

Revision ID: 0001
Revises: 
Create Date: 2026-10-31 22:30:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = '0001'
down_revision: Union[str, None] = None
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    # 1. Create dedicated schema if not exists
    op.execute(sa.text("CREATE SCHEMA IF NOT EXISTS yakusoku_auth"))

    # Hardening: Isolate schema from Supabase PostgREST roles (anon & authenticated)
    op.execute(sa.text("""
        DO $$
        BEGIN
            IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
                REVOKE ALL ON SCHEMA yakusoku_auth FROM anon;
                ALTER DEFAULT PRIVILEGES IN SCHEMA yakusoku_auth REVOKE ALL ON TABLES FROM anon;
            END IF;
            IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
                REVOKE ALL ON SCHEMA yakusoku_auth FROM authenticated;
                ALTER DEFAULT PRIVILEGES IN SCHEMA yakusoku_auth REVOKE ALL ON TABLES FROM authenticated;
            END IF;
        END $$;
    """))

    # 2. Table: users
    op.create_table(
        'users',
        sa.Column('id', sa.Uuid(), nullable=False),
        sa.Column('email', sa.String(length=255), nullable=False),
        sa.Column('username', sa.String(length=50), nullable=False),
        sa.Column('password_hash', sa.String(length=255), nullable=False),
        sa.Column('avatar_url', sa.String(length=1024), nullable=True),
        sa.Column('is_active', sa.Boolean(), server_default=sa.true(), nullable=False),
        sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.Column('updated_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.PrimaryKeyConstraint('id'),
        schema='yakusoku_auth'
    )
    op.create_index('ix_yakusoku_auth_users_email', 'users', ['email'], unique=True, schema='yakusoku_auth')
    op.create_index('ix_yakusoku_auth_users_username', 'users', ['username'], unique=True, schema='yakusoku_auth')

    # 3. Table: user_sessions
    op.create_table(
        'user_sessions',
        sa.Column('id', sa.Uuid(), nullable=False),
        sa.Column('user_id', sa.Uuid(), nullable=False),
        sa.Column('refresh_token_hash', sa.String(length=64), nullable=False),
        sa.Column('token_family_id', sa.Uuid(), nullable=False),
        sa.Column('is_consumed', sa.Boolean(), server_default=sa.false(), nullable=False),
        sa.Column('is_revoked', sa.Boolean(), server_default=sa.false(), nullable=False),
        sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.Column('expires_at', sa.DateTime(timezone=True), nullable=False),
        sa.Column('last_used_at', sa.DateTime(timezone=True), nullable=True),
        sa.Column('revoked_at', sa.DateTime(timezone=True), nullable=True),
        sa.Column('client_ip', sa.String(length=45), nullable=True),
        sa.Column('user_agent', sa.String(length=512), nullable=True),
        sa.ForeignKeyConstraint(['user_id'], ['yakusoku_auth.users.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('id'),
        schema='yakusoku_auth'
    )
    op.create_index('ix_yakusoku_auth_user_sessions_refresh_token_hash', 'user_sessions', ['refresh_token_hash'], unique=True, schema='yakusoku_auth')
    op.create_index('ix_yakusoku_auth_user_sessions_token_family_id', 'user_sessions', ['token_family_id'], unique=False, schema='yakusoku_auth')
    op.create_index('ix_yakusoku_auth_user_sessions_user_id', 'user_sessions', ['user_id'], unique=False, schema='yakusoku_auth')
    op.create_index('idx_sessions_family_active', 'user_sessions', ['token_family_id', 'is_revoked'], unique=False, schema='yakusoku_auth')

    # 4. Table: rate_limit_buckets
    op.create_table(
        'rate_limit_buckets',
        sa.Column('key', sa.String(length=128), nullable=False),
        sa.Column('window_start', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.Column('request_count', sa.Integer(), server_default='1', nullable=False),
        sa.PrimaryKeyConstraint('key'),
        schema='yakusoku_auth'
    )


def downgrade() -> None:
    op.drop_table('rate_limit_buckets', schema='yakusoku_auth')
    op.drop_table('user_sessions', schema='yakusoku_auth')
    op.drop_table('users', schema='yakusoku_auth')
    op.execute(sa.text("DROP SCHEMA IF EXISTS yakusoku_auth CASCADE"))
