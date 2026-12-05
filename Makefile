.DEFAULT_GOAL := test
.PHONY: test test-u test-ct

# Unit and component tests, with the coverage check
test:
	./mvnw clean verify

# Unit tests only
test-u:
	./mvnw clean test -DexcludedGroups=component

# Component tests only (needs Docker)
test-ct:
	./mvnw clean test -Dgroups=component
