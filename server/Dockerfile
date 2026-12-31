FROM node:24-alpine
WORKDIR /app
COPY forum.mjs .
RUN mkdir /data && chown node:node /data
USER node
VOLUME /data
HEALTHCHECK --interval=30s --timeout=4s --start-period=5s CMD wget -qO- http://127.0.0.1:8080/health || exit 1
CMD ["node", "forum.mjs"]
