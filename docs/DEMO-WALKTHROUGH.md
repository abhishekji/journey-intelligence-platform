# Interview demo (10–15 minutes)
1. Explain Adobe aggregate analytics vs first-party journey event data vs ELK technical logs.
2. Start Compose, backend and frontend.
3. Import the three sample files.
4. Show KPI cards, daily trend, funnel and technical service errors.
5. Change date filters and call `/api/analytics/comparison` for comparable periods.
6. Show ClickHouse schema and explain partition/order keys.
7. Explain daily scheduler and production adapter/checkpoint seam.
8. Explain AWS mapping and billion-row scaling path.

Be transparent: the included Adobe dataset is synthetic aggregate data; no live Adobe tenant is called. The scheduled job is a safe extension point, not a falsely claimed production connector. The scaffold is a local demo, not production-hardened billion-event infrastructure.
