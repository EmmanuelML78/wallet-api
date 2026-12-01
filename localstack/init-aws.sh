#!/bin/sh
# Runs inside LocalStack once it is ready: creates the event bus the API publishes
# to and an SQS queue that receives every wallet event (what a consumer would read).
set -eu

awslocal events create-event-bus --name wallet-events
QUEUE_URL=$(awslocal sqs create-queue --queue-name wallet-activity --query QueueUrl --output text)
QUEUE_ARN=$(awslocal sqs get-queue-attributes --queue-url "$QUEUE_URL" \
  --attribute-names QueueArn --query Attributes.QueueArn --output text)
awslocal events put-rule --name wallet-to-activity --event-bus-name wallet-events \
  --event-pattern '{"source":["wallet-api"]}'
awslocal events put-targets --rule wallet-to-activity --event-bus-name wallet-events \
  --targets "Id=activity-queue,Arn=$QUEUE_ARN"
echo "wallet-events bus routed to $QUEUE_URL"
