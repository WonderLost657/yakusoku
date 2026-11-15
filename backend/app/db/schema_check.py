"""Read-only compatibility check. Does not provision or mutate hosted schemas."""
from sqlalchemy import inspect
from sqlalchemy.ext.asyncio import AsyncConnection
from app.models import Base


async def missing_schema_objects(connection: AsyncConnection) -> list[str]:
    def check(sync_connection):
        inspector = inspect(sync_connection)
        missing = []
        translations = sync_connection.get_execution_options().get('schema_translate_map', {})
        for table in Base.metadata.sorted_tables:
            schema = translations.get(table.schema, table.schema)
            if not inspector.has_table(table.name, schema=schema):
                missing.append(table.fullname)
                continue
            existing = {col['name'] for col in inspector.get_columns(table.name, schema=schema)}
            missing.extend(f'{table.fullname}.{col.name}' for col in table.columns if col.name not in existing)
        return missing
    return await connection.run_sync(check)
