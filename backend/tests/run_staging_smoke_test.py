"""
Staging Smoke Test Runner for Yakusoku Milestone 31D.25R.
Safely exercises Supabase authentication, feedback RPC sync, fresh-session readback,
derived taste profile calculation, neutral tombstones, and RLS cross-account isolation
against an explicitly authorized isolated staging environment.

Guardrail: Never runs against production. Requires explicit STAGING environment variables.
"""

import argparse
import asyncio
import os
import sys
from pathlib import Path

# Add backend directory to python path
backend_dir = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(backend_dir))

from tests.feedback_live_check import verify


def parse_args():
    parser = argparse.ArgumentParser(description="Yakusoku Supabase Staging Smoke Test")
    parser.add_argument("--url", default=os.getenv("STAGING_SUPABASE_URL"), help="Staging Supabase URL")
    parser.add_argument("--anon-key", default=os.getenv("STAGING_SUPABASE_ANON_KEY"), help="Staging Supabase Anon Key")
    parser.add_argument("--db-url", default=os.getenv("STAGING_DATABASE_URL"), help="Staging PostgreSQL connection URL")
    parser.add_argument("--email", default=os.getenv("STAGING_TEST_USER_EMAIL"), help="Staging test account email")
    parser.add_argument("--password", default=os.getenv("STAGING_TEST_USER_PASSWORD"), help="Staging test account password")
    parser.add_argument("--dry-run", action="store_true", help="Validate prerequisites without executing network writes")
    return parser.parse_args()


async def main():
    args = parse_args()

    print("======================================================================")
    print("      YAKUSOKU MILESTONE 31D.25R: SUPABASE STAGING SMOKE TEST         ")
    print("======================================================================")

    # 1. Prerequisite Validation
    prerequisites = {
        "Staging Supabase URL": bool(args.url),
        "Staging Supabase Anon Key": bool(args.anon_key),
        "Staging Database URL": bool(args.db_url),
        "Staging Test User Email": bool(args.email),
        "Staging Test User Password": bool(args.password),
    }

    print("\n[Stage 1: Deployment & Prerequisite Check]")
    all_ready = True
    for item, ready in prerequisites.items():
        status = "READY" if ready else "MISSING"
        print(f"  - {item:<30}: [{status}]")
        if not ready:
            all_ready = False

    migration_file = backend_dir.parent / "supabase" / "migrations" / "20261113_feedback_taste_sync.sql"
    migration_exists = migration_file.exists()
    print(f"  - Migration File Exists         : [{'READY' if migration_exists else 'MISSING'}] ({migration_file.name})")

    if not migration_exists:
        all_ready = False

    if args.dry_run or not all_ready:
        print("\n[Result]: STAGING SMOKE TEST PREPARED.")
        if not all_ready:
            print("Status: BLOCKED (Missing staging credentials / environment configuration).")
            print("Safe guardrail active: Live writes aborted to prevent accidental mutation of production state.")
            print("\nTo execute once staging project is provisioned:")
            print("  python backend/tests/run_staging_smoke_test.py \\")
            print("    --url https://<staging-project>.supabase.co \\")
            print("    --anon-key <staging-anon-key> \\")
            print("    --db-url postgresql://... \\")
            print("    --email test-staging-user@example.com \\")
            print("    --password <test-password>")
        else:
            print("Status: DRY-RUN PASSED. All parameters validated successfully.")
        return 0 if all_ready else 2

    # 2. Live Execution against Staging Environment
    print("\n[Stage 2: Live Smoke Test Execution]")
    config = {
        "SUPABASE_URL": args.url,
        "SUPABASE_ANON_KEY": args.anon_key,
    }
    credentials = {
        "email": args.email,
        "password": args.password,
    }

    try:
        report = await verify(credentials, config, args.db_url)
        print("\n[Stage 3: Verification Results]")
        for check, passed in report.items():
            print(f"  - {check:<45}: [{'PASSED' if passed else 'FAILED'}]")

        if all(report.values()):
            print("\nOVERALL STATUS: PASSED (Staging smoke test completed with 100% success).")
            return 0
        else:
            print("\nOVERALL STATUS: FAILED (One or more smoke test checks failed).")
            return 1
    except Exception as e:
        print(f"\n[Execution Error]: {type(e).__name__}: {e}")
        return 1


if __name__ == "__main__":
    sys.exit(asyncio.run(main()))
