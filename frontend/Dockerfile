FROM node:24-alpine
WORKDIR /app
COPY server.mjs package.json ./
COPY public ./public
USER node
EXPOSE 3000
CMD ["node", "server.mjs"]
