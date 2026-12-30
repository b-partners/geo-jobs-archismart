# Deployment permissions

No long-lived AWS key and no admin role: GitHub Actions assumes a role through OIDC, for the `preprod` and `prod` branches only.

| Role | Assumed by | Purpose |
|---|---|---|
| `geo-jobs-archismart-<env>-DeployRole` | `cd-*` workflows | Drive the CloudFormation stacks |
| `geo-jobs-archismart-<env>-CfnExecutionRole` | CloudFormation | Manage the resources, without granting IAM permissions |
| `geo-jobs-archismart-<env>-OpsRole` | Health checks and maintenance workflows | DLQ redrive, old versions removal |
| `geo-jobs-archismart-<env>-ExecutionRole` | Lambdas | Runtime |

This application has no scheduled event: the schedules belong to geo-jobs and are deployed from its repository only.
External services settings are read from the `/geo-jobs/<env>/` parameters, shared with geo-jobs.

The roles live in `cf-stacks/ci-permission-stack.yml` and `cf-stacks/compute-permission-stack.yml`.
The CI never deploys these two stacks: being able to edit its own permissions would make it admin.

## Setup, once per environment

Requires an AWS admin profile. Do not push to the environment branch between steps 1 and 4:
the former `cd-compute-permission` workflow would restore the admin rights.

This application only has a `prod` environment.

1. `AWS_PROFILE=<admin> .shell/bootstrap-iam.sh ci prod`
2. `AWS_PROFILE=<admin> .shell/bootstrap-iam.sh runtime prod`
3. In GitHub, *Settings > Secrets and variables > Actions > Variables*, set `PROD_AWS_ACCOUNT_ID`.
4. Merge into `prod`, then check a detection, an export, an email and a zone tiling import.
5. Once it works, deactivate then delete the former AWS access keys and their GitHub secrets.

The lambdas have full access to the application bucket only. To let zone tiling imports list external buckets,
set `IMPORT_BUCKETS=<bucket-a,bucket-b>` in step 2: it is optional and remembered between runs.

## Afterwards

Pushes deploy as usual. Rerun the script only when permissions change, e.g. when the code calls a new
AWS service or when a stack gets a new type of resource: edit the template, then run the matching command.

If the lambdas get `AccessDenied` errors, `.shell/bootstrap-iam.sh rollback <env>` gives them their admin
rights back immediately. Fix the template, then run `runtime` again.
