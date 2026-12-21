#!/usr/bin/env bash
set -euo pipefail
mkdir -p parser-test
javac -d parser-test app/src/main/java/com/vj/agent/Commands.java app/src/main/java/com/vj/agent/CartWorkflow.java tests/CommandsTest.java tests/CartWorkflowTest.java
java -cp parser-test com.vj.agent.CommandsTest
java -cp parser-test com.vj.agent.CartWorkflowTest
