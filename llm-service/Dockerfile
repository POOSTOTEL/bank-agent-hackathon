# syntax=docker/dockerfile:1
# Контекст сборки - корень репозитория: профилю stub нужен contracts/reference/scenarios.yaml.
# Раскладка /srv повторяет репозиторий, поэтому путь к сценариям по умолчанию верен и в образе.

FROM python:3.12.16-slim-trixie AS build
COPY --from=ghcr.io/astral-sh/uv:0.13.10 /uv /usr/local/bin/uv
ENV UV_COMPILE_BYTECODE=1 \
    UV_LINK_MODE=copy \
    UV_PYTHON_DOWNLOADS=never \
    UV_PROJECT_ENVIRONMENT=/srv/llm-service/.venv
WORKDIR /srv/llm-service
COPY llm-service/pyproject.toml llm-service/uv.lock llm-service/.python-version ./
RUN --mount=type=cache,target=/root/.cache/uv \
    uv sync --frozen --no-dev --no-install-project

FROM python:3.12.16-slim-trixie
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /srv/llm-service
COPY --from=build /srv/llm-service/.venv .venv
COPY contracts/reference/scenarios.yaml /srv/contracts/reference/scenarios.yaml
COPY llm-service/config config
COPY llm-service/app app
ENV PATH="/srv/llm-service/.venv/bin:$PATH" \
    PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1
USER app
EXPOSE 8000
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=5 \
    CMD ["python", "-c", "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health', timeout=2)"]
ENTRYPOINT ["python", "-m", "app"]
