FROM node:24-alpine
WORKDIR /app
COPY --chown=node:node probe.mjs server.mjs ./
ENV NODE_ENV=production
USER node
EXPOSE 8080
CMD ["node", "server.mjs"]
