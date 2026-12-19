FROM node:24-alpine
WORKDIR /app
COPY index.html server.mjs ./
COPY css/ ./css/
COPY js/ ./js/
USER node
EXPOSE 8080
CMD ["node", "server.mjs"]
