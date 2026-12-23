FROM node:22-alpine AS builder
WORKDIR /workspace

# Build Admin Dashboard
COPY admin-dashboard/package*.json ./admin-dashboard/
RUN cd admin-dashboard && npm ci
COPY admin-dashboard ./admin-dashboard
RUN cd admin-dashboard && npm run build

# Build Backend
COPY backend/package*.json ./backend/
RUN apk add --no-cache python3 make g++ && cd backend && npm ci
COPY backend ./backend
COPY data ./data
RUN cd backend && npm run build

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production
COPY --from=builder /workspace/backend/dist ./dist
COPY --from=builder /workspace/backend/node_modules ./node_modules
COPY --from=builder /workspace/backend/package.json ./package.json
COPY --from=builder /workspace/data ../data
COPY --from=builder /workspace/admin-dashboard/dist ../admin-dashboard/dist

EXPOSE 8080
CMD ["node", "dist/server.js"]
