FROM node:22-alpine

WORKDIR /app
RUN chown node:node /app
USER node

COPY --chown=node:node package*.json ./
RUN npm ci \
    && sha256sum package.json package-lock.json > node_modules/.dependency-checksums

COPY --chown=node:node . .

EXPOSE 5173

# Compose preserves node_modules across container recreations.
CMD ["sh", "-ec", "if ! sha256sum -c node_modules/.dependency-checksums >/dev/null 2>&1; then npm ci; sha256sum package.json package-lock.json > node_modules/.dependency-checksums; fi; exec npm run dev -- --host 0.0.0.0 --port 5173"]
