FROM node:24-alpine
# For production, pin the base image by digest: FROM node:24-alpine@sha256:...
ENV NODE_ENV=production
WORKDIR /app
COPY package.json package-lock.json .npmrc ./
RUN npm ci --omit=dev && npm cache clean --force
COPY src ./src
# Files stay owned by root, so the app cannot rewrite its own code.
USER node
EXPOSE 3000
# Exec form and no npm: SIGTERM must reach the node process.
CMD ["node", "src/server.ts"]
