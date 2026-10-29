from sqlalchemy import create_engine
from sqlalchemy.pool import NullPool

import config

engine = create_engine(config.DATABASE_URL_SYNC, poolclass=NullPool)
