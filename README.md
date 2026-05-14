# 校园极端事件预警系统

这是一个“传感器告警 -> 消息中间件 -> 风险决策 -> 部门处置 -> Web 展示”的课程项目。

## 组成

- `src/`：Node.js 原型
- `python_service_b/`：Python FastAPI 服务 B
- `test.py`：告警模拟器
- `deploy/`：部署脚本和服务配置
- `test/`：Node.js 测试

## 本地运行

### Node.js 原型

```bash
npm start
```

默认地址：
`http://127.0.0.1:3000/`

测试：

```bash
npm test
npm run smoke
```

### Python FastAPI 服务 B

```bash
.\.venv\Scripts\python.exe -m uvicorn python_service_b.main:app --host 127.0.0.1 --port 3001
```

默认地址：
`http://127.0.0.1:3001/`

自检：

```bash
.\.venv\Scripts\python.exe python_service_b\smoke.py
```

### 告警模拟器

```bash
python test.py --count 100 --host 10.100.164.32 --port 61613
```

只打印消息：

```bash
python test.py --dry-run --count 3
```

## 常用接口

- `GET /api/status`
- `GET /api/snapshot`
- `GET /api/events`
- `GET /api/decisions`
- `GET /api/actions`
- `POST /api/sensors/report`
- `POST /api/demo/seed`

Python 服务 B 额外提供：

- `GET /api/health`
- `GET /api/topic-demo/actions`
- `POST /api/topic-demo/report`
