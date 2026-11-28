# VistaStream standalone sign-in rollout

The application no longer launches or requires the VistaID app. It intentionally reuses the existing Supabase Auth UUID and vs_user_data row to preserve previously created accounts, favorites and progress. Linking replaces the Auth email on that UUID (other clients sharing that identity will see the new email). Existing signed-in installations adopt their existing local profiles; a new account does not inherit another account's local profiles. Unassigned local data is retained, not erased.

Before merging this PR or publishing an APK:
1. Restore Vista Cloud and confirm DB is ACTIVE_HEALTHY. Back up existing auth metadata and vs_user_data.
2. Apply `supabase/schema/vs-account.sql` (additive, no data replacement), deploy the new vs-auth Edge Function (JWT gateway off, explicit validation for signed actions), verify RLS and grants.
3. Configure the hosted Auth Magic Link, Confirm Signup and Change Email templates to include {{ .Token }} and confirm email delivery works (custom SMTP may be required); keep email confirmation and secure email change enabled.
4. Verify existing account OTP preserves UUID and cloud rows, sign up with a new email, link an unused email via both confirmations, reject all previously reserved emails, expire/redeem QR once, reject mismatched code, test TV D-pad and mobile scanner.
5. Check cloud sync with actual account across phone and TV, logout isolation, and APK signature. Existing cloud format stores one combined favorites/progress dataset per account; separate cloud datasets per local profile are not part of this change. The existing cloud dataset is mapped to a designated primary local profile per account; other local profiles are retained and are not merged into that dataset.
6. Merge only after these checks, then release with GitHub Actions.

No data destruction or auth user replacement is necessary. Historical addresses that ceased to be associated with an Auth user before this migration cannot be reconstructed from the current rows.
