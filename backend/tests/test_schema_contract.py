import uuid
import pytest
from sqlalchemy import text
from sqlalchemy.ext.asyncio import create_async_engine
from app.models import Base
from app.db.schema_check import missing_schema_objects
from tests.test_sync_postgres import URL


@pytest.mark.skipif(not URL, reason='Disposable PostgreSQL URL not provided')
@pytest.mark.asyncio
async def test_schema_checker_detects_missing_tables_and_columns_without_ddl():
    assert '@127.0.0.1:' in URL and URL.endswith('/remediation')
    engine = create_async_engine(URL)
    # Use a transaction-scoped schema translation; rollback restores all fixtures.
    schema='test_'+uuid.uuid4().hex
    try:
        async with engine.connect() as connection:
            transaction=await connection.begin()
            await connection.execute(text(f'CREATE SCHEMA {schema}'))
            connection=await connection.execution_options(schema_translate_map={'public':schema,'yakusoku_auth':schema})
            await connection.run_sync(Base.metadata.create_all)
            assert await missing_schema_objects(connection) == []
            await connection.execute(text(f'ALTER TABLE {schema}.notifications DROP COLUMN body'))
            assert 'public.notifications.body' in await missing_schema_objects(connection)
            await connection.execute(text(f'DROP TABLE {schema}.notification_devices'))
            assert 'public.notification_devices' in await missing_schema_objects(connection)
            await transaction.rollback()
    finally:
        await engine.dispose()


@pytest.mark.skipif(not URL, reason='Disposable PostgreSQL URL not provided')
@pytest.mark.asyncio
async def test_alembic_fresh_and_repeated_upgrade_documents_public_prerequisite():
    import asyncio
    import os
    import sys
    from pathlib import Path
    import uuid
    assert '@127.0.0.1:' in URL and URL.endswith('/remediation')
    name='remediation_'+uuid.uuid4().hex
    admin=create_async_engine(URL,isolation_level='AUTOCOMMIT')
    target=URL.rsplit('/',1)[0]+'/'+name
    try:
        async with admin.connect() as connection:
            await connection.execute(text(f'CREATE DATABASE {name}'))
        env=dict(os.environ,DATABASE_URL=target,DATABASE_MIGRATION_URL=target)
        for _ in range(2):
            process=await asyncio.create_subprocess_exec(
                sys.executable,'-m','alembic','upgrade','head',
                cwd=str(Path(__file__).resolve().parents[1]),env=env,
                stdout=asyncio.subprocess.PIPE,stderr=asyncio.subprocess.PIPE,
            )
            out,err=await process.communicate()
            assert process.returncode == 0, (out+err).decode()
        engine=create_async_engine(target)
        try:
            async with engine.connect() as connection:
                missing=await missing_schema_objects(connection)
                assert 'public.anime_library' in missing
                assert 'public.notifications' in missing
                assert 'public.taste_profiles' in missing
                assert not any(p.startswith('yakusoku_auth.') for p in missing)
        finally:
            await engine.dispose()
    finally:
        async with admin.connect() as connection:
            await connection.execute(text(f'DROP DATABASE IF EXISTS {name}'))
        await admin.dispose()
