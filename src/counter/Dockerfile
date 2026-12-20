FROM python:3.14-slim
WORKDIR /app
# 先裝套件再複製程式，只改程式時就不用重新安裝套件
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY app.py .
# 不用 root 執行
USER 10001
EXPOSE 8080
CMD ["gunicorn", "--bind", "0.0.0.0:8080", "--workers", "2", "--no-control-socket", "--access-logfile", "-", "app:app"]
