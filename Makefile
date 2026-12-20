.PHONY: setup demo stop check server-check web-check mobile-check
setup:
	python3 scripts/setup-demo.py

demo: setup
	docker compose up --build

stop:
	docker compose down

server-check:
	cd server && mvn -B -ntp verify

web-check:
	cd web && npm ci && npm test && npm run build && npm audit --audit-level=high

mobile-check:
	cd mobile && flutter pub get && flutter analyze && flutter test

check: server-check web-check mobile-check

.PHONY: openapi
openapi:
	python3 scripts/generate-openapi.py
