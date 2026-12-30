#!/bin/bash
# Creates or updates the IAM roles of geo-jobs-archismart. Run once per environment by an AWS admin,
# then only when the permissions change. See doc/deployment-permissions.md
set -euo pipefail

REGION=eu-west-3
OIDC_HOST=token.actions.githubusercontent.com
ADMIN_POLICY=arn:aws:iam::aws:policy/AdministratorAccess
STACKS_DIR="$(cd "$(dirname "$0")/../cf-stacks" && pwd)"

usage() {
  cat >&2 <<USAGE
Usage: [AWS_PROFILE=admin] $0 <command> <preprod|prod>
  ci        create the GitHub OIDC provider and the CI roles (changes nothing for the running app)
  runtime   replace the admin rights of the lambdas with the minimal ones
  rollback  give the admin rights back to the lambdas, in case of emergency
Optional variable, kept from the previous run when unset:
  IMPORT_BUCKETS=bucket-a,bucket-b  (runtime) external buckets that zone tiling imports may list
USAGE
  exit 1
}

[ $# -eq 2 ] || usage
COMMAND=$1
ENV=$2
case "$COMMAND" in ci | runtime | rollback) ;; *) usage ;; esac
case "$ENV" in preprod | prod) ;; *) usage ;; esac
RUNTIME_ROLE="geo-jobs-archismart-$ENV-ExecutionRole"

deploy_stack() { # name, template, parameters...
  local name=$1 template=$2
  shift 2
  aws cloudformation deploy --region "$REGION" --stack-name "$name" \
    --template-file "$STACKS_DIR/$template" --capabilities CAPABILITY_NAMED_IAM \
    --no-fail-on-empty-changeset --tags app=geo-jobs-archismart "env=$ENV" user:poja=geo-jobs-archismart \
    --parameter-overrides "Env=$ENV" "$@"
}

create_oidc_provider() {
  local arn="arn:aws:iam::$ACCOUNT_ID:oidc-provider/$OIDC_HOST" providers audiences
  providers=$(aws iam list-open-id-connect-providers --query 'OpenIDConnectProviderList[].Arn' --output text)
  if ! grep -qF "$arn" <<<"$providers"; then
    aws iam create-open-id-connect-provider --url "https://$OIDC_HOST" --client-id-list sts.amazonaws.com >/dev/null
    echo "GitHub OIDC provider created."
    return
  fi
  audiences=$(aws iam get-open-id-connect-provider --open-id-connect-provider-arn "$arn" --query ClientIDList --output text)
  if ! grep -qwF sts.amazonaws.com <<<"$audiences"; then
    aws iam add-client-id-to-open-id-connect-provider --open-id-connect-provider-arn "$arn" --client-id sts.amazonaws.com
  fi
  echo "GitHub OIDC provider already exists."
}

ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
echo "Account: $ACCOUNT_ID ($(aws sts get-caller-identity --query Arn --output text))"
read -r -p "Run '$COMMAND' for '$ENV' on this account? [y/N] " answer
[ "$answer" = y ] || { echo "Aborted."; exit 1; }

case "$COMMAND" in
ci)
  create_oidc_provider
  deploy_stack "$ENV-ci-permission-geo-jobs-archismart" ci-permission-stack.yml
  echo "Done. Now set the GitHub Actions variable ${ENV^^}_AWS_ACCOUNT_ID to $ACCOUNT_ID"
  ;;
runtime)
  params=()
  if [ -n "${IMPORT_BUCKETS+x}" ]; then
    arns=
    [ -z "$IMPORT_BUCKETS" ] || arns="arn:aws:s3:::${IMPORT_BUCKETS//,/,arn:aws:s3:::}"
    params+=("ImportBucketArns=$arns")
  fi
  deploy_stack "$ENV-permission-geo-jobs-archismart" compute-permission-stack.yml ${params[@]+"${params[@]}"}
  # A previous rollback attached it outside of CloudFormation
  attached=$(aws iam list-attached-role-policies --role-name "$RUNTIME_ROLE" --query 'AttachedPolicies[].PolicyArn' --output text)
  if grep -qF "$ADMIN_POLICY" <<<"$attached"; then
    aws iam detach-role-policy --role-name "$RUNTIME_ROLE" --policy-arn "$ADMIN_POLICY"
  fi
  echo "Done. $RUNTIME_ROLE is no longer admin."
  ;;
rollback)
  aws iam attach-role-policy --role-name "$RUNTIME_ROLE" --policy-arn "$ADMIN_POLICY"
  echo "Done. $RUNTIME_ROLE is admin again, run 'runtime' to revert."
  ;;
esac
