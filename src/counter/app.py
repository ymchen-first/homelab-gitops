"""造訪計數器：每打開一次網頁，數字就加 1。數字存在 Redis，不在程式裡。"""
import os
import socket
from functools import cache

from flask import Flask
from redis.cluster import RedisCluster
from redis.exceptions import RedisClusterException, RedisError

app = Flask(__name__)


@cache
def redis_client():
    # 第一次用到時才連線，之後重複使用
    return RedisCluster(
        host=os.environ["REDIS_HOST"],
        port=6379,
        password=os.environ["REDIS_PASSWORD"],
        decode_responses=True,
        socket_connect_timeout=2,
        socket_timeout=2,
    )


@app.get("/")
def index():
    try:
        count = redis_client().incr("counter")
    except (RedisError, RedisClusterException) as error:
        app.logger.error("Redis error: %s", error)
        return "<h1>Redis 暫時連不上，請稍後重新整理</h1>", 503
    return f"<h1>第 {count} 次造訪</h1><p>這次由 {socket.gethostname()} 這個 pod 處理</p>"


@app.get("/healthz")
def healthz():
    return "ok"
