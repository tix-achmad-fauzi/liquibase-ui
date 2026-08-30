#!/usr/bin/env bash
set -euo pipefail

echo "liquibase-ui clean-machine smoke checklist"
echo "1) Install native package on a machine without Java."
echo "2) Launch app and verify First launch screen appears within 5s."
echo "3) Click Rescan drivers and verify empty-state guidance."
echo "4) Add a user-supplied JDBC jar to ~/.liquibase-ui/drivers."
echo "5) Click Rescan drivers and verify the driver appears in Drivers view."
echo "6) Open a Git project and verify navigation routes to Overview."
echo "7) Complete first migration in <=10 minutes total."
