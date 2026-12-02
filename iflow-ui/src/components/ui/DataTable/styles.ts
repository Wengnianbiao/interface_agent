import type { SxProps, Theme } from '@mui/material/styles'

export const dataTableStyles = {
  quickSearchRoot: {
    p: 3,
  },
  quickSearchRow: {
    display: 'grid',
    gridTemplateColumns: { xs: '1fr', md: 'minmax(280px, 1fr) auto' },
    alignItems: 'center',
    gap: 2,
    width: '100%',
  },
  quickSearchField: {
    width: '100%',
    maxWidth: { md: 520 },
  },
  quickSearchCreateButton: {
    display: 'flex',
    justifyContent: 'flex-end',
  },
  quickSearchDescription: {
    display: 'flex',
    alignItems: 'center',
    gridColumn: { xs: '1', md: '1 / -1' },
  },
  card: {
    overflow: 'hidden',
    bgcolor: 'background.paper',
  },
  toolbar: {
    display: 'flex',
    minHeight: 64,
    alignItems: 'center',
    justifyContent: 'space-between',
    flexWrap: 'wrap',
    gap: 2,
    px: 2,
    py: 1,
    borderBottom: 1,
    borderColor: 'divider',
  },
  toolbarMain: {
    display: 'flex',
    minWidth: 0,
    flex: 1,
    alignItems: 'center',
    gap: 1.5,
  },
  toolbarActions: {
    display: 'flex',
    flexShrink: 0,
    alignItems: 'center',
    gap: 1,
    ml: 'auto',
  },
  pagination: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'flex-end',
    flexWrap: 'wrap',
    columnGap: 2,
    rowGap: 1,
    minHeight: 52,
    px: 2,
    py: 1,
    color: 'text.secondary',
    typography: 'body2',
  },
  paginationGroup: {
    display: 'flex',
    alignItems: 'center',
    gap: 0.75,
    whiteSpace: 'nowrap',
  },
  paginationPages: {
    '& .MuiPagination-ul': {
      justifyContent: 'flex-end',
      rowGap: 0.5,
    },
    '& .MuiPaginationItem-root.Mui-selected, & .MuiPaginationItem-root.Mui-selected:hover': {
      bgcolor: 'var(--iflow-color-primary-soft)',
      color: 'primary.main',
      fontWeight: 600,
    },
    '& .MuiPaginationItem-root.Mui-focusVisible': {
      outline: '2px solid currentColor',
      outlineOffset: -2,
    },
  },
  pageSizeSelect: {
    height: 30,
    fontSize: 'inherit',
  },
  pageInput: {
    width: 60,
    height: 30,
    fontSize: 'inherit',
    '& input': {
      px: 0.75,
      textAlign: 'center',
      appearance: 'textfield',
      '&::-webkit-inner-spin-button, &::-webkit-outer-spin-button': { appearance: 'none' },
    },
  },
} satisfies Record<string, SxProps<Theme>>
