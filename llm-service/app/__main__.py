"""Starts the service: python -m app."""

import uvicorn

from app.main import create_app

HOST = "0.0.0.0"
PORT = 8000

if __name__ == "__main__":
    # log_config=None keeps the JSON logging configured by the application.
    uvicorn.run(create_app(), host=HOST, port=PORT, log_config=None, access_log=False)
