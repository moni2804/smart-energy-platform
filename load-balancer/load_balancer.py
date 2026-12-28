"""Load Balancing Service (Assignment 3).

Single consumer of the central device-data queue. Every measurement is routed to
one Monitoring replica's dedicated ingest queue (monitoring.ingest.1 .. N) using
consistent hashing on device_id:

* all measurements of the same device always reach the same replica, so the
  hourly aggregation (read-modify-write on hourly_consumption) is never executed
  concurrently by two replicas for the same device/hour, and the message order
  per device is preserved;
* devices are spread evenly thanks to virtual nodes on the hash ring;
* changing N moves only ~1/N of the devices to another replica.
"""
import bisect
import hashlib
import json
import os
import time
from collections import Counter

import pika

HOST = os.getenv('RABBITMQ_HOST', 'rabbitmq')
USER = os.getenv('RABBITMQ_USER', 'dsuser')
PASSWORD = os.getenv("RABBITMQ_PASSWORD", "")
SOURCE = os.getenv('SOURCE_QUEUE', 'device.measurements.queue')
QUEUE_PREFIX = os.getenv('INGEST_QUEUE_PREFIX', 'monitoring.ingest.')
REPLICAS = int(os.getenv('MONITORING_REPLICAS', '3'))
VIRTUAL_NODES = int(os.getenv('VIRTUAL_NODES', '100'))


def _hash(key: str) -> int:
    return int(hashlib.md5(key.encode('utf-8')).hexdigest(), 16)


class ConsistentHashRing:
    def __init__(self, nodes, virtual_nodes):
        self._ring = sorted((_hash(f'{node}#{v}'), node) for node in nodes for v in range(virtual_nodes))
        self._keys = [h for h, _ in self._ring]

    def node_for(self, key: str) -> str:
        index = bisect.bisect(self._keys, _hash(key)) % len(self._keys)
        return self._ring[index][1]


QUEUES = [f'{QUEUE_PREFIX}{i}' for i in range(1, REPLICAS + 1)]
RING = ConsistentHashRing(QUEUES, VIRTUAL_NODES)


def select_queue(body: bytes) -> str:
    try:
        device_id = str(json.loads(body).get('device_id') or '')
    except (ValueError, AttributeError):
        device_id = ''
    # Malformed messages still go somewhere deterministic; Monitoring logs/rejects them.
    return RING.node_for(device_id or body.decode('utf-8', 'ignore'))


def main():
    stats = Counter()
    while True:
        try:
            params = pika.ConnectionParameters(HOST, credentials=pika.PlainCredentials(USER, PASSWORD),
                                               heartbeat=60, blocked_connection_timeout=120)
            connection = pika.BlockingConnection(params)
            channel = connection.channel()
            channel.queue_declare(queue=SOURCE, durable=True)
            for queue in QUEUES:
                channel.queue_declare(queue=queue, durable=True)
            channel.confirm_delivery()

            def dispatch(ch, method, props, body):
                target = select_queue(body)
                try:
                    ch.basic_publish(exchange='', routing_key=target, body=body,
                                     properties=pika.BasicProperties(delivery_mode=2, content_type='application/json',
                                                                     correlation_id=getattr(props, 'correlation_id', None)),
                                     mandatory=True)
                    ch.basic_ack(method.delivery_tag)
                    stats[target] += 1
                    print(f'[LOAD-BALANCER] consistent-hash -> {target} | totals={dict(stats)}', flush=True)
                except Exception:
                    ch.basic_nack(method.delivery_tag, requeue=True)
                    raise

            channel.basic_qos(prefetch_count=10)
            channel.basic_consume(queue=SOURCE, on_message_callback=dispatch)
            print(f'[LOAD-BALANCER] single consumer of {SOURCE}; strategy=consistent hashing '
                  f'({VIRTUAL_NODES} virtual nodes/replica); targets={QUEUES}', flush=True)
            channel.start_consuming()
        except Exception as exc:
            print(f'[LOAD-BALANCER] reconnecting after: {exc}', flush=True)
            time.sleep(5)


if __name__ == '__main__':
    main()
