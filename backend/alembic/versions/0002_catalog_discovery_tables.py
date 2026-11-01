"""catalog discovery tables

Revision ID: 0002
Revises: 0001
Create Date: 2026-11-01 00:00:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = '0002'
down_revision: Union[str, None] = '0001'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    schema = 'yakusoku_auth'

    # 1. canonical_anime
    op.create_table(
        'canonical_anime',
        sa.Column('id', sa.Uuid(), nullable=False),
        sa.Column('title', sa.String(length=500), nullable=False),
        sa.Column('title_normalized', sa.String(length=500), nullable=False),
        sa.Column('poster_url', sa.String(length=1024), nullable=True),
        sa.Column('synopsis', sa.Text(), nullable=True),
        sa.Column('status', sa.String(length=50), nullable=True),
        sa.Column('season', sa.String(length=50), nullable=True),
        sa.Column('year', sa.Integer(), nullable=True),
        sa.Column('episode_count', sa.Integer(), nullable=True),
        sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.Column('updated_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.PrimaryKeyConstraint('id'),
        schema=schema,
    )
    op.create_index('ix_yakusoku_auth_canonical_anime_title', 'canonical_anime', ['title'], unique=False, schema=schema)
    op.create_index('ix_yakusoku_auth_canonical_anime_title_normalized', 'canonical_anime', ['title_normalized'], unique=False, schema=schema)

    # 2. provider_anime_mappings
    op.create_table(
        'provider_anime_mappings',
        sa.Column('id', sa.Uuid(), nullable=False),
        sa.Column('canonical_anime_id', sa.Uuid(), nullable=False),
        sa.Column('provider_id', sa.String(length=50), nullable=False),
        sa.Column('provider_anime_id', sa.String(length=255), nullable=False),
        sa.Column('provider_url', sa.String(length=1024), nullable=True),
        sa.Column('metadata_payload', sa.JSON(), nullable=True),
        sa.Column('last_crawled_at', sa.DateTime(timezone=True), nullable=True),
        sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.Column('updated_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.ForeignKeyConstraint(['canonical_anime_id'], ['yakusoku_auth.canonical_anime.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('id'),
        sa.UniqueConstraint('provider_id', 'provider_anime_id', name='uq_provider_anime'),
        schema=schema,
    )
    op.create_index('ix_yakusoku_auth_provider_anime_mappings_canonical_anime_id', 'provider_anime_mappings', ['canonical_anime_id'], unique=False, schema=schema)
    op.create_index('ix_yakusoku_auth_provider_anime_mappings_provider_id', 'provider_anime_mappings', ['provider_id'], unique=False, schema=schema)
    op.create_index('ix_yakusoku_auth_provider_anime_mappings_provider_anime_id', 'provider_anime_mappings', ['provider_anime_id'], unique=False, schema=schema)

    # 3. canonical_episodes
    op.create_table(
        'canonical_episodes',
        sa.Column('id', sa.Uuid(), nullable=False),
        sa.Column('canonical_anime_id', sa.Uuid(), nullable=False),
        sa.Column('episode_number', sa.Float(), nullable=False),
        sa.Column('title', sa.String(length=500), nullable=True),
        sa.Column('is_filler', sa.Boolean(), server_default=sa.false(), nullable=False),
        sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.Column('updated_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.ForeignKeyConstraint(['canonical_anime_id'], ['yakusoku_auth.canonical_anime.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('id'),
        sa.UniqueConstraint('canonical_anime_id', 'episode_number', name='uq_canonical_anime_episode'),
        schema=schema,
    )
    op.create_index('ix_yakusoku_auth_canonical_episodes_canonical_anime_id', 'canonical_episodes', ['canonical_anime_id'], unique=False, schema=schema)

    # 4. provider_episode_mappings
    op.create_table(
        'provider_episode_mappings',
        sa.Column('id', sa.Uuid(), nullable=False),
        sa.Column('canonical_episode_id', sa.Uuid(), nullable=False),
        sa.Column('provider_id', sa.String(length=50), nullable=False),
        sa.Column('provider_episode_id', sa.String(length=255), nullable=False),
        sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.ForeignKeyConstraint(['canonical_episode_id'], ['yakusoku_auth.canonical_episodes.id'], ondelete='CASCADE'),
        sa.PrimaryKeyConstraint('id'),
        sa.UniqueConstraint('provider_id', 'provider_episode_id', name='uq_provider_episode'),
        schema=schema,
    )
    op.create_index('ix_yakusoku_auth_provider_episode_mappings_canonical_episode_id', 'provider_episode_mappings', ['canonical_episode_id'], unique=False, schema=schema)
    op.create_index('ix_yakusoku_auth_provider_episode_mappings_provider_id', 'provider_episode_mappings', ['provider_id'], unique=False, schema=schema)
    op.create_index('ix_yakusoku_auth_provider_episode_mappings_provider_episode_id', 'provider_episode_mappings', ['provider_episode_id'], unique=False, schema=schema)

    # 5. crawl_executions
    op.create_table(
        'crawl_executions',
        sa.Column('id', sa.Uuid(), nullable=False),
        sa.Column('provider_id', sa.String(length=50), nullable=False),
        sa.Column('job_type', sa.String(length=50), nullable=False),
        sa.Column('status', sa.String(length=50), nullable=False),
        sa.Column('items_discovered', sa.Integer(), server_default='0', nullable=False),
        sa.Column('items_updated', sa.Integer(), server_default='0', nullable=False),
        sa.Column('error_message', sa.Text(), nullable=True),
        sa.Column('started_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.Column('finished_at', sa.DateTime(timezone=True), nullable=True),
        sa.Column('duration_seconds', sa.Float(), nullable=True),
        sa.PrimaryKeyConstraint('id'),
        schema=schema,
    )
    op.create_index('ix_yakusoku_auth_crawl_executions_provider_id', 'crawl_executions', ['provider_id'], unique=False, schema=schema)

    # 6. provider_health_records
    op.create_table(
        'provider_health_records',
        sa.Column('id', sa.Uuid(), nullable=False),
        sa.Column('provider_id', sa.String(length=50), nullable=False),
        sa.Column('is_healthy', sa.Boolean(), nullable=False),
        sa.Column('response_time_ms', sa.Float(), nullable=False),
        sa.Column('status_code', sa.Integer(), nullable=True),
        sa.Column('error_message', sa.Text(), nullable=True),
        sa.Column('checked_at', sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.PrimaryKeyConstraint('id'),
        schema=schema,
    )
    op.create_index('ix_yakusoku_auth_provider_health_records_provider_id', 'provider_health_records', ['provider_id'], unique=False, schema=schema)

    # 7. scheduler_locks
    op.create_table(
        'scheduler_locks',
        sa.Column('lock_name', sa.String(length=100), nullable=False),
        sa.Column('locked_by', sa.String(length=100), nullable=False),
        sa.Column('acquired_at', sa.DateTime(timezone=True), nullable=False),
        sa.Column('expires_at', sa.DateTime(timezone=True), nullable=False),
        sa.Column('fencing_token', sa.Integer(), server_default='1', nullable=False),
        sa.PrimaryKeyConstraint('lock_name'),
        schema=schema,
    )


def downgrade() -> None:
    schema = 'yakusoku_auth'
    op.drop_table('scheduler_locks', schema=schema)
    op.drop_table('provider_health_records', schema=schema)
    op.drop_table('crawl_executions', schema=schema)
    op.drop_table('provider_episode_mappings', schema=schema)
    op.drop_table('canonical_episodes', schema=schema)
    op.drop_table('provider_anime_mappings', schema=schema)
    op.drop_table('canonical_anime', schema=schema)
