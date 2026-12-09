// Creates fresh local-only settings without overwriting existing configuration.
const { randomBytes } = require('node:crypto');
const { writeFileSync } = require('node:fs');
const secret = () => randomBytes(32).toString('hex');
writeFileSync('.env.atlas', [
  'JWT_SECRET=' + secret(),
  'DB_PASSWORD=' + secret(),
  'ATLAS_DEMO_PASSWORD=' + secret(),
  'SPRING_PROFILES_ACTIVE=dev,demo',
  '',
].join('\n'), { flag: 'wx', mode: 0o600 });
console.log('Created .env.atlas for the local Compose stack.');
