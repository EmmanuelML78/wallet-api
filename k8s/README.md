# Running the API on Kubernetes

The same image you build with Docker, running on a local cluster: a
**Deployment** keeps two API pods alive, a **Service** gives them one stable
address, and PostgreSQL runs next to them.

```
┌──────────────────────────────── cluster ─────────────────────────────────┐
│                                                                           │
│  Service: wallet-api  ──routes to──►  Pods: wallet-api x2 (Spring, :8080)  │
│   (stable name)                              │                            │
│                                              │ DB_URL                     │
│                                              ▼                            │
│  Service: wallet-postgres  ──routes to──►  Pod: wallet-postgres (:5432)    │
│                                              │                            │
│                                              ▼                            │
│                                   PersistentVolumeClaim (1Gi)             │
└───────────────────────────────────────────────────────────────────────────┘
   ▲ kubectl port-forward brings wallet-api to http://localhost:8080
```

## What you need

- A local cluster: **Docker Desktop** (enable Kubernetes), **minikube** or **kind**.
- `kubectl` pointing at it: `kubectl config current-context`.

## Quick path

```bash
# 1. Build the image (from the repository root)
docker build -t wallet-api:local .

# 2. Make the image visible to the cluster
#    - Docker Desktop: nothing to do, it shares your Docker images.
#    - minikube:  minikube image load wallet-api:local
#    - kind:      kind load docker-image wallet-api:local

# 3. Create the key that signs JWTs, once. Both replicas use it, so a token from
#    one pod is valid on the other. Never commit this file.
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
kubectl create secret generic wallet-api-jwt --from-file=JWT_PRIVATE_KEY=jwt-private.pem
rm jwt-private.pem

# 4. Apply the manifests
kubectl apply -f k8s/

# 5. Wait until every pod is Running and Ready
kubectl get pods -w

# 6. Reach the API from your machine
kubectl port-forward svc/wallet-api 8080:8080
```

Then open http://localhost:8080/swagger-ui.html.

The API pods may restart once or twice while Postgres is still starting: the
startup probe gives them time, and Kubernetes retries until the database answers.

## What each file does

| File            | Objects                               | Purpose                                              |
|-----------------|---------------------------------------|------------------------------------------------------|
| `config.yaml`   | ConfigMap, Secret                     | Environment variables for the API and Postgres        |
| `postgres.yaml` | PersistentVolumeClaim, Deployment, Service | A single Postgres instance with persistent storage |
| `api.yaml`      | Deployment, Service                   | Two stateless API replicas with health probes         |

## Clean up

```bash
kubectl delete -f k8s/
```

## Beyond a local cluster

- Store secrets in a secret manager, not in `config.yaml`.
- Use a managed PostgreSQL instead of `postgres.yaml`.
- Add an Ingress (or Gateway) with TLS in front of the `wallet-api` Service.
- Add a HorizontalPodAutoscaler: the API is stateless, so it scales out freely.
