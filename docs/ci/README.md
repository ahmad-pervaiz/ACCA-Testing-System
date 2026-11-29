# CI activation pending GitHub authorization

The complete workflow is preserved in `github-actions.yml`. GitHub rejected the migration push because the connected OAuth credential lacks the `workflow` scope. It is stored here temporarily so application changes can be published without activating a workflow using insufficient authorization.

After reauthorizing the connection with workflow permission, move this file to `.github/workflows/ci.yml`, commit and push. Verify both frontend and backend jobs pass, then configure branch protection to require them. No CI execution or branch protection is claimed until GitHub confirms those actions.
