# AWS evolution

| Local | AWS |
|---|---|
| React Vite | S3 + CloudFront |
| Spring Boot local JVM | ECS Fargate or EKS behind ALB |
| Redpanda | Amazon MSK |
| ClickHouse container | ClickHouse Cloud on AWS or managed/self-managed cluster |
| Elasticsearch | Elastic Cloud / Amazon OpenSearch Service |
| Sample files | S3 landing bucket + lifecycle |
| Local env vars | Secrets Manager + KMS |
| Prometheus | Amazon Managed Prometheus / Grafana |

Place application and data services in private subnets; expose React through CloudFront and APIs through ALB. Use IAM task roles, Secrets Manager, TLS, KMS, OIDC and RBAC. Never hardcode credentials.

For billions of events: partition Kafka by journeyId; autoscale consumers from lag; shard ClickHouse by stable journey hash; use replicated MergeTree, materialized views, S3 archive, workload isolation, query quotas, caching and load tests. Actual capacity depends on event width, ingest rate, query mix, retention, replication and hardware.
