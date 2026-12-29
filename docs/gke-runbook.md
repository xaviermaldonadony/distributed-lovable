# Pause and rebuild the GKE cluster

Production runs on GKE Autopilot (`lovable-me-cluster`, `us-central1`, project `lovable-me-514601`) at `luvable.fyi`. Autopilot bills per running pod, so a running cluster costs roughly $100/month. To pause the project, tear the cluster down and rebuild it from this runbook.

> The default `gcloud` project on the dev machine may differ. Always pass `--project lovable-me-514601`.

## What lives outside this repo

| Item | Where | Notes |
| --- | --- | --- |
| App secrets | `k8s/.env` (git-ignored), password manager | Template: `k8s/.env-example` |
| Porkbun API keys | `k8s/.env`, password manager | Porkbun dashboard, Account, API Access. Enable API access on `luvable.fyi` |
| cert-manager | installed by hand | v1.22.0 |
| ingress-nginx | installed by hand | controller v1.8.1 |
| porkbun-webhook | Helm chart 0.1.5 | `groupName=porkbun.acme.luvable.fyi` |
| DNS records | Porkbun | The LB IP is ephemeral, so A records change on every rebuild |
| CI secrets | GitHub Actions | `GCP_CLUSTER`, `GCP_ZONE`, `GCP_WORKLOAD_IDENTITY_PROVIDER`, `GCP_SERVICE_ACCOUNT`, `DOCKERHUB_*` |
| Images | Docker Hub `xaviermaldonadony/lovable-*` | Survive a teardown |

Recreate the cluster with the **same name and region** so the CI secrets stay valid.

## Porkbun API keys (add or rotate)

The keys live in a Kubernetes secret, never in the repo. The RBAC in `k8s/infra/porkbun-rbac.yaml` only allows the webhook's service account to `get` the secret named `porkbun-api-credentials` in `cert-manager`. It contains no keys and does not change when keys rotate.

1. In Porkbun, create a key pair (Account, API Access) and enable API access on `luvable.fyi`.
2. Put the values in `k8s/.env` as `PORKBUN_API_KEY` and `PORKBUN_SECRET_KEY`.
3. Create or update the secret. This form also works for rotation:
   ```bash
   set -a; source k8s/.env; set +a
   kubectl -n cert-manager create secret generic porkbun-api-credentials \
     --from-literal=api-key="$PORKBUN_API_KEY" --from-literal=secret-key="$PORKBUN_SECRET_KEY" \
     --dry-run=client -o yaml | kubectl apply -f -
   ```
4. Apply the RBAC: `kubectl apply -f k8s/infra/porkbun-rbac.yaml`
5. Install the webhook (first time only), then apply the issuer:
   ```bash
   git clone https://github.com/mdonoughe/porkbun-webhook   # outside this repo
   helm install porkbun-webhook <clone>/deploy/porkbun-webhook \
     -n cert-manager --set groupName=porkbun.acme.luvable.fyi
   kubectl apply -f k8s/infra/cert-manager-issuer.yaml
   ```

Rotation is step 3 only. The webhook reads the secret on each challenge, so there is nothing to redeploy. Delete the old key in Porkbun afterwards.

Cautions: commands containing keys land in shell history (clear the line). Keep the real keys in a password manager too, because the cluster secret disappears with the cluster. If you later want secrets managed without typing commands, use Google Secret Manager with External Secrets Operator.

## Full teardown

1. Back up secrets. Print them and store them in a password manager (never commit):
   ```bash
   kubectl -n lovable-core get secret app-secrets -o json \
     | jq -r '.data | to_entries[] | "\(.key)=\(.value | @base64d)"'
   kubectl -n cert-manager get secret porkbun-api-credentials -o json \
     | jq -r '.data | to_entries[] | "\(.key)=\(.value | @base64d)"'
   ```
   Confirm `k8s/.env` has every key from `k8s/.env-example`.
2. Delete the load balancer first so GCP releases the forwarding rule: `kubectl delete ns ingress-nginx`
3. Delete the workloads and disks: `kubectl delete ns lovable-core lovable-previews`
4. Delete the cluster:
   ```bash
   gcloud container clusters delete lovable-me-cluster --region us-central1 --project lovable-me-514601
   ```
5. Check for leftovers (all should be empty), then confirm in Billing the next day:
   ```bash
   gcloud compute disks list --project lovable-me-514601
   gcloud compute forwarding-rules list --project lovable-me-514601
   gcloud compute addresses list --project lovable-me-514601
   ```

Data in Postgres, MinIO, Kafka and Redis is lost. Re-seed the MinIO starter project from your backup after rebuilding.

## Rebuild

1. Create the cluster and fetch credentials:
   ```bash
   gcloud container clusters create-auto lovable-me-cluster --region us-central1 --project lovable-me-514601
   gcloud container clusters get-credentials lovable-me-cluster --region us-central1 --project lovable-me-514601
   ```
2. Install cert-manager and ingress-nginx (versions above; confirm the URLs before use):
   ```bash
   kubectl apply -f https://github.com/cert-manager/cert-manager/releases/download/v1.22.0/cert-manager.yaml
   kubectl apply -f https://raw.githubusercontent.com/kubernetes/ingress-nginx/controller-v1.8.1/deploy/static/provider/cloud/deploy.yaml
   ```
3. Namespaces and shared config: `kubectl apply -f k8s/infra/namespaces.yaml`
4. App secrets, without the Porkbun lines:
   ```bash
   grep -v '^PORKBUN_' k8s/.env > "$TMPDIR/app.env"
   kubectl -n lovable-core create secret generic app-secrets --from-env-file="$TMPDIR/app.env"
   rm "$TMPDIR/app.env"
   ```
5. Porkbun secret, RBAC, webhook and issuer: see "Porkbun API keys", steps 3 to 5.
6. Stateful services, then apps, then networking:
   ```bash
   kubectl apply -f k8s/stateful/
   kubectl apply -f k8s/services/ -f k8s/proxy/proxy-deployment.yaml
   kubectl apply -f k8s/infra/core-network-policies.yaml -f k8s/infra/preview-network-policies.yaml \
     -f k8s/infra/runner-pool.yaml -f k8s/infra/ingress.yaml
   ```
7. Get the new IP with `kubectl -n ingress-nginx get svc ingress-nginx-controller` and point the Porkbun A records at it: `luvable.fyi`, `www`, `api` and `*.previews`.
8. Wait for certificates (`kubectl get certificate -A`), then smoke-test https://luvable.fyi.

## Future: scale to zero instead of teardown

Keeps the cluster, disks, data and certs. Resume takes minutes. You still pay the load balancer, disks, and the cluster fee (which the one-free-cluster monthly credit normally offsets).

```bash
# pause
kubectl -n lovable-core scale deploy --all --replicas=0
kubectl -n lovable-core scale statefulset --all --replicas=0
# resume: start statefulsets first, then deployments, with --replicas=1 (or the original counts)
```
